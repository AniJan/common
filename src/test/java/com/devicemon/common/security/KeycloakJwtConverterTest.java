package com.devicemon.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakJwtConverterTest {

    private final KeycloakJwtConverter converter = new KeycloakJwtConverter();

    @Test
    void mapsKnownRealmRolesToSpringAuthoritiesAndIgnoresKeycloakDefaults() {
        Jwt jwt = token(List.of("CUSTOMER", "offline_access", "default-roles-devicemon", "uma_authorization"));

        var authorities = converter.convert(jwt).getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();

        assertThat(authorities).containsExactly("ROLE_CUSTOMER");
    }

    @Test
    void tokenWithoutRealmAccessHasNoAuthorities() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now()).build();

        assertThat(converter.convert(jwt).getAuthorities()).isEmpty();
    }

    @Test
    void readsCustomerOrganizationClaim() {
        UUID org = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("realm_access", Map.of("roles", List.of("CUSTOMER")))
                .claim("customer_org_id", org.toString())
                .issuedAt(Instant.now())
                .build();

        CurrentUser user = KeycloakJwtConverter.toCurrentUser(jwt);

        assertThat(user.customerOrgId()).isEqualTo(org);
        assertThat(user.belongsTo(org)).isTrue();
        assertThat(user.belongsTo(UUID.randomUUID())).isFalse();
    }

    @Test
    void buildsCurrentUserFromSubjectRolesAndAuthTime() {
        UUID id = UUID.randomUUID();
        Instant authTime = Instant.parse("2026-12-15T10:00:00Z");
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256")
                .subject(id.toString())
                .claim("preferred_username", "admin@devicemon.local")
                .claim("realm_access", Map.of("roles", List.of("ADMIN")))
                .claim("auth_time", authTime)
                .issuedAt(authTime.plusSeconds(60))
                .build();

        CurrentUser user = KeycloakJwtConverter.toCurrentUser(jwt);

        assertThat(user.id()).isEqualTo(id);
        assertThat(user.isAdmin()).isTrue();
        assertThat(user.authenticatedAt()).isEqualTo(authTime);
        assertThat(user.customerOrgId()).isNull();
    }

    private static Jwt token(List<String> roles) {
        return Jwt.withTokenValue("t").header("alg", "RS256")
                .subject(UUID.randomUUID().toString())
                .claim("realm_access", Map.of("roles", roles))
                .issuedAt(Instant.now())
                .build();
    }
}
