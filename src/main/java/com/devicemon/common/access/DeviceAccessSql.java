package com.devicemon.common.access;

/**
 * SQL building blocks over the device projection tables, for native queries that must return
 * only rows the caller may see. Compile-time constants, so usable inside {@code @Query}.
 *
 * <pre>
 *   WHERE (:admin = TRUE OR r.device_id IN (ACCESSIBLE_DEVICE_IDS))
 * </pre>
 * Needs parameters {@code :orgId} (caller's customer organization, null if none) and {@code :userId}.
 * A CUSTOMER matches through his organization, a TECHNICIAN through his assignments.
 * Explicit CASTs: a null parameter otherwise reaches PostgreSQL untyped ("uuid = bytea").
 */
public final class DeviceAccessSql {

    public static final String ACCESSIBLE_DEVICE_IDS =
            "SELECT dp.device_id FROM device_projection dp WHERE dp.customer_org_id = CAST(:orgId AS uuid) "
                    + "UNION SELECT dpt.device_id FROM device_projection_technician dpt "
                    + "WHERE dpt.technician_id = CAST(:userId AS uuid)";

    private DeviceAccessSql() {
    }
}
