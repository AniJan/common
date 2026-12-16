package com.devicemon.common.tracing;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Carries a trace across an asynchronous hop that Micrometer cannot see, such as the transactional
 * outbox: the W3C {@code traceparent} of the business transaction is stored with the outbox row,
 * and the relay (another thread, seconds later) continues that trace when it publishes.
 * Without this every outbox-published event would start a new, disconnected trace.
 * No-op when tracing is not on the classpath / disabled.
 */
@RequiredArgsConstructor
public class TraceContextCarrier {

    static final String TRACEPARENT = "traceparent";

    private final ObjectProvider<Tracer> tracer;
    private final ObjectProvider<Propagator> propagator;

    /** The current span as a W3C traceparent header value, or null if there is no active trace. */
    public String capture() {
        Tracer t = tracer.getIfAvailable();
        Propagator p = propagator.getIfAvailable();
        Span current = t == null ? null : t.currentSpan();
        if (p == null || current == null) {
            return null;
        }
        Map<String, String> carrier = new HashMap<>();
        p.inject(current.context(), carrier, Map::put);
        return carrier.get(TRACEPARENT);
    }

    /** Runs {@code action} inside a new child span of the captured trace. */
    public <T> T continueTrace(String traceparent, String spanName, Supplier<T> action) {
        Tracer t = tracer.getIfAvailable();
        Propagator p = propagator.getIfAvailable();
        if (t == null || p == null || traceparent == null) {
            return action.get();
        }
        Span span = p.extract(Map.of(TRACEPARENT, traceparent), Map::get).name(spanName).start();
        try (Tracer.SpanInScope ignored = t.withSpan(span)) {
            return action.get();
        } catch (RuntimeException e) {
            span.error(e);
            throw e;
        } finally {
            span.end();
        }
    }
}
