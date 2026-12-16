package com.devicemon.common.access;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Opt-in ({@code common.device-access.enabled=true}): only services that hold the projection tables. */
@AutoConfiguration(after = JdbcTemplateAutoConfiguration.class)
@ConditionalOnProperty(prefix = "common.device-access", name = "enabled", havingValue = "true")
public class DeviceAccessAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public DeviceProjectionStore deviceProjectionStore(NamedParameterJdbcTemplate jdbc) {
        return new DeviceProjectionStore(jdbc);
    }
}
