package com.devicemon.common.outbox;

import com.devicemon.common.tracing.TraceContextCarrier;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Polls unpublished outbox rows and sends them to Kafka (at-least-once).
 *
 * <ul>
 *   <li>{@code FOR UPDATE SKIP LOCKED} lets several service replicas run the relay
 *       concurrently without publishing the same row twice in the normal case.</li>
 *   <li>Rows are marked published only after the broker acknowledged them (acks=all).
 *       A crash in between causes a re-send, which consumers tolerate (versioned snapshots /
 *       idempotency keys).</li>
 *   <li>For high volume, replace polling with CDC (Debezium outbox event router).</li>
 * </ul>
 */
@Slf4j
@RequiredArgsConstructor
public class OutboxRelay {

    private static final String SELECT_BATCH = """
            SELECT id, topic, message_key, payload, trace_parent
              FROM outbox_event
             WHERE published_at IS NULL
             ORDER BY id
             LIMIT ?
               FOR UPDATE SKIP LOCKED
            """;

    private final JdbcTemplate jdbcTemplate;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties properties;
    private final TraceContextCarrier tracing;

    @Scheduled(fixedDelayString = "${common.outbox.poll-interval-ms:500}")
    public void publishPending() {
        Integer published;
        do {
            published = transactionTemplate.execute(status -> publishBatch());
        } while (published != null && published == properties.batchSize());
    }

    private int publishBatch() {
        List<OutboxRow> rows = jdbcTemplate.query(SELECT_BATCH,
                (rs, i) -> new OutboxRow(rs.getLong("id"), rs.getString("topic"),
                        rs.getString("message_key"), rs.getString("payload"), rs.getString("trace_parent")),
                properties.batchSize());
        if (rows.isEmpty()) {
            return 0;
        }
        try {
            // Send the whole batch first, then wait: keeps per-key ordering (same producer,
            // same partition, idempotent producer) while avoiding one round-trip per row.
            // Each send runs inside a span continuing the originating request's trace; the Kafka
            // producer observation then writes that context into the record headers.
            var futures = rows.stream()
                    .map(r -> tracing == null
                            ? kafkaTemplate.send(r.topic(), r.key(), r.payload())
                            : tracing.continueTrace(r.traceParent(), "outbox publish " + r.topic(),
                                    () -> kafkaTemplate.send(r.topic(), r.key(), r.payload())))
                    .toList();
            for (var future : futures) {
                future.get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
            }
        } catch (Exception e) {
            // Roll back: rows stay unpublished and will be retried on the next tick.
            log.warn("Outbox publish failed, will retry: {}", e.getMessage());
            throw new IllegalStateException("Outbox publish failed", e);
        }
        jdbcTemplate.batchUpdate("UPDATE outbox_event SET published_at = now() WHERE id = ?",
                rows, rows.size(), (ps, row) -> ps.setLong(1, row.id()));
        return rows.size();
    }

    @Scheduled(cron = "${common.outbox.cleanup-cron:0 0 * * * *}")
    public void deletePublished() {
        int deleted = jdbcTemplate.update(
                "DELETE FROM outbox_event WHERE published_at < now() - (? * INTERVAL '1 second')",
                properties.retention().toSeconds());
        if (deleted > 0) {
            log.info("Removed {} published outbox rows", deleted);
        }
    }

    private record OutboxRow(long id, String topic, String key, String payload, String traceParent) {
    }

}
