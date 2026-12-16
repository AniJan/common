package com.devicemon.common.security;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.core.convert.converter.Converter;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Maps a Keycloak access token to Spring Security authorities.
 * Keycloak puts realm roles in {@code realm_access.roles}; each becomes {@code ROLE_<NAME>},
 * so {@code hasRole('ADMIN')} works. Built-in Keycloak roles (offline_access, default-roles-*)
 * are ignored: only roles this platform knows about grant anything.
 */
public class KeycloakJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final Set<String> KNOWN_ROLES =
            Set.of(Roles.ADMIN, Roles.CUSTOMER, Roles.TECHNICIAN, Roles.DEVICE_GATEWAY);

    @Override
    public AbstractAuthenticationToken convert(@NonNull Jwt jwt) {
        Collection<GrantedAuthority> authorities = extractRoles(jwt).stream()
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
        String name = jwt.getClaimAsString("preferred_username");
        return new JwtAuthenticationToken(jwt, authorities, name != null ? name : jwt.getSubject());
    }

    public static Set<String> extractRoles(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> roles)) {
            return Set.of();
        }
        return roles.stream()
                .map(String::valueOf)
                .map(String::toUpperCase)
                .filter(KNOWN_ROLES::contains)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static final String CUSTOMER_ORG_CLAIM = "customer_org_id";

    public static CurrentUser toCurrentUser(Jwt jwt) {
        Instant authTime = jwt.getClaimAsInstant("auth_time");
        String org = jwt.getClaimAsString(CUSTOMER_ORG_CLAIM);
        return new CurrentUser(UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsString("preferred_username"),
                extractRoles(jwt),
                org == null || org.isBlank() ? null : UUID.fromString(org),
                authTime != null ? authTime : jwt.getIssuedAt());
    }
}
