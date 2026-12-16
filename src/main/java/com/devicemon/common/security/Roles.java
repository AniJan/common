package com.devicemon.common.security;

/**
 * Keycloak realm roles. Human roles: ADMIN, CUSTOMER, TECHNICIAN.
 * DEVICE_GATEWAY is a technical role given to the service accounts of ingest clients.
 * Constants (not an enum) so they can be used inside {@code @PreAuthorize} expressions.
 */
public final class Roles {
    public static final String ADMIN = "ADMIN";
    public static final String CUSTOMER = "CUSTOMER";
    public static final String TECHNICIAN = "TECHNICIAN";
    public static final String DEVICE_GATEWAY = "DEVICE_GATEWAY";

    private Roles() {
    }
}
