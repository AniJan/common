package com.devicemon.common.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Declares the Keycloak bearer token in every service's OpenAPI document, so Swagger UI shows an
 * "Authorize" button and "Try it out" sends {@code Authorization: Bearer <token>}.
 * Get a token with {@code infra/scripts/token.sh <user>} and paste it (without "Bearer ").
 */
@AutoConfiguration
@ConditionalOnClass(OpenAPI.class)
public class OpenApiAutoConfiguration {

    public static final String BEARER_SCHEME = "bearer-jwt";

    @Bean
    @ConditionalOnMissingBean
    public OpenAPI devicemonOpenApi(@Value("${spring.application.name:service}") String serviceName) {
        return new OpenAPI()
                .info(new Info()
                        .title(serviceName + " API")
                        .version("v1")
                        .description("DeviceMon " + serviceName + ". All endpoints need a Keycloak access token: "
                                + "click Authorize and paste the output of infra/scripts/token.sh <user>."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Keycloak access token (realm devicemon), valid 5 minutes")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
