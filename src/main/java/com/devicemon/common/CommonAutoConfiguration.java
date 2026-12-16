package com.devicemon.common;

import com.devicemon.common.kafka.EventDeserializationException;
import com.devicemon.common.kafka.EventJson;
import com.devicemon.common.outbox.OutboxProperties;
import com.devicemon.common.outbox.OutboxRelay;
import com.devicemon.common.outbox.OutboxWriter;
import com.devicemon.common.tracing.TraceContextCarrier;
import org.springframework.beans.factory.ObjectProvider;
import com.devicemon.common.web.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.ExponentialBackOff;

@AutoConfiguration(after = {KafkaAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
        TransactionAutoConfiguration.class})
@EnableConfigurationProperties(OutboxProperties.class)
public class CommonAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public EventJson eventJson(ObjectMapper objectMapper) {
        return new EventJson(objectMapper);
    }

    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    /**
     * Retries transient failures with exponential back-off, then parks the record on
     * {@code <topic>.DLT} so one bad message never blocks a partition.
     */
    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        var recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate);
        var backOff = new ExponentialBackOff(200L, 2.0);
        backOff.setMaxElapsedTime(10_000L);
        var handler = new DefaultErrorHandler(recoverer, backOff);
        handler.addNotRetryableExceptions(EventDeserializationException.class, IllegalArgumentException.class);
        return handler;
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean(JdbcTemplate.class)
    @ConditionalOnProperty(prefix = "common.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
    @EnableScheduling
    static class OutboxConfiguration {

        @Bean
        OutboxWriter outboxWriter(JdbcTemplate jdbcTemplate, EventJson eventJson,
                                  ObjectProvider<TraceContextCarrier> tracing) {
            return new OutboxWriter(jdbcTemplate, eventJson, tracing.getIfAvailable());
        }

        @Bean
        OutboxRelay outboxRelay(JdbcTemplate jdbcTemplate, KafkaTemplate<String, String> kafkaTemplate,
                                TransactionTemplate transactionTemplate, OutboxProperties properties,
                                ObjectProvider<TraceContextCarrier> tracing) {
            return new OutboxRelay(jdbcTemplate, kafkaTemplate, transactionTemplate, properties,
                    tracing.getIfAvailable());
        }
    }
}
