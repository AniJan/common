package com.devicemon.common.outbox;

import com.devicemon.common.kafka.EventJson;
import com.devicemon.common.tracing.TraceContextCarrier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional outbox: the event row is written in the SAME database transaction as the
 * business change, so "state changed but event lost" (dual-write problem) cannot happen.
 * {@link OutboxRelay} ships the rows to Kafka asynchronously.
 *
 * <p>Propagation MANDATORY makes it impossible to call this outside a business transaction.
 */
@RequiredArgsConstructor
public class OutboxWriter {

    private static final String INSERT_SQL =
            "INSERT INTO outbox_event (topic, message_key, payload, trace_parent) VALUES (?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;
    private final EventJson eventJson;
    private final TraceContextCarrier tracing;

    /** Also stores the current trace context, so the published event stays in the request's trace. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String topic, String key, Object event) {
        jdbcTemplate.update(INSERT_SQL, topic, key, eventJson.write(event), capture());
    }

    /** Null-value record: lets log compaction remove the key from a compacted topic. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void appendTombstone(String topic, String key) {
        jdbcTemplate.update(INSERT_SQL, topic, key, null, capture());
    }

    private String capture() {
        return tracing == null ? null : tracing.capture();
    }
}
