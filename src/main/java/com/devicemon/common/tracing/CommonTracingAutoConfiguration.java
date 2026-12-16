package com.devicemon.common.tracing;

import com.devicemon.common.outbox.OutboxRelay;
import io.micrometer.observation.ObservationPredicate;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Tracing conventions shared by all services. The heavy lifting is Spring Boot's: Micrometer
 * Tracing with the OpenTelemetry bridge, W3C propagation over HTTP and Kafka headers (Kafka
 * observation enabled in each service's config), OTLP export, traceId/spanId in every log line.
 */
@AutoConfiguration
@ConditionalOnClass(Tracer.class)
public class CommonTracingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TraceContextCarrier traceContextCarrier(ObjectProvider<Tracer> tracer,
                                                   ObjectProvider<Propagator> propagator) {
        return new TraceContextCarrier(tracer, propagator);
    }

    /**
     * The outbox relay polls every 500 ms; a span per poll would bury real traces. Its publishes
     * still produce spans, as children of the original request (see TraceContextCarrier).
     */
    @Bean
    public ObservationPredicate ignoreOutboxPollingSpans() {
        return (name, context) -> !(context instanceof ScheduledTaskObservationContext scheduled
                && OutboxRelay.class.isAssignableFrom(scheduled.getTargetClass()));
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public WebMvcConfigurer currentUserTracingConfigurer(ObjectProvider<Tracer> tracer) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(new CurrentUserTracingInterceptor(tracer));
            }
        };
    }
}
