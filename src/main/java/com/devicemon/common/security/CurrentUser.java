package com.devicemon.common.security;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * The caller, as asserted by the Keycloak access token.
 *
 * @param id               token subject = user id in user-service = device_technician.technician_id
 * @param customerOrgId    claim {@code customer_org_id}; set only for CUSTOMER users. Mapped from a Keycloak
 *                         user attribute that only admins can edit (otherwise a user could move himself
 *                         into another company)
 * @param authenticatedAt  claim {@code auth_time} (interactive login), falls back to {@code iat}
 */
public record CurrentUser(UUID id, String username, Set<String> roles, UUID customerOrgId, Instant authenticatedAt) {

    public CurrentUser {
        roles = Set.copyOf(roles);
    }

    public boolean isAdmin() {
        return roles.contains(Roles.ADMIN);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    /** True if this user acts on behalf of the given customer organization. */
    public boolean belongsTo(UUID organizationId) {
        return organizationId != null && organizationId.equals(customerOrgId) && hasRole(Roles.CUSTOMER);
    }
}
