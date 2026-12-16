package com.devicemon.common.access;

import com.devicemon.common.security.CurrentUser;
import com.devicemon.common.security.Roles;
import com.devicemon.common.web.NotFoundException;
import java.sql.Types;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Local read model of devices (status + access model), fed from device.events by each consuming
 * service. Used for two things: validating ingest/rule requests and authorizing device-scoped
 * reads, both without a runtime call to device-service.
 *
 * <p>Requires these tables in the service's own schema (see README of this library):
 * {@code device_projection(device_id PK, status, customer_org_id, version)} and
 * {@code device_projection_technician(device_id, technician_id, PK both)}.
 */
@RequiredArgsConstructor
public class DeviceProjectionStore {

    private final NamedParameterJdbcTemplate jdbc;

    /**
     * Version-guarded upsert of a device snapshot. Returns false for stale/duplicate events.
     * Takes a row lock on the device, which serializes with {@link #lockStatus(UUID)}.
     */
    @Transactional
    public boolean apply(UUID deviceId, String status, UUID customerOrgId, Set<UUID> technicianIds, long version) {
        var params = new MapSqlParameterSource()
                .addValue("id", deviceId)
                .addValue("status", status)
                .addValue("customerOrgId", customerOrgId, Types.OTHER)
                .addValue("version", version);
        int updated = jdbc.update("""
                INSERT INTO device_projection (device_id, status, customer_org_id, version)
                VALUES (:id, :status, :customerOrgId, :version)
                ON CONFLICT (device_id) DO UPDATE
                   SET status = EXCLUDED.status, customer_org_id = EXCLUDED.customer_org_id,
                       version = EXCLUDED.version
                 WHERE device_projection.version < EXCLUDED.version
                """, params);
        if (updated == 0) {
            return false;
        }
        jdbc.update("DELETE FROM device_projection_technician WHERE device_id = :id", params);
        if (!technicianIds.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO device_projection_technician (device_id, technician_id) VALUES (:id, :tech)",
                    technicianIds.stream()
                            .map(t -> new MapSqlParameterSource().addValue("id", deviceId).addValue("tech", t))
                            .toArray(MapSqlParameterSource[]::new));
        }
        return true;
    }

    public Optional<String> findStatus(UUID deviceId) {
        return jdbc.query("SELECT status FROM device_projection WHERE device_id = :id",
                new MapSqlParameterSource("id", deviceId), (rs, i) -> rs.getString(1)).stream().findFirst();
    }

    public Map<UUID, String> findStatuses(Collection<UUID> deviceIds) {
        Map<UUID, String> result = new HashMap<>();
        if (!deviceIds.isEmpty()) {
            jdbc.query("SELECT device_id, status FROM device_projection WHERE device_id IN (:ids)",
                    new MapSqlParameterSource("ids", deviceIds),
                    rs -> {
                        result.put(rs.getObject("device_id", UUID.class), rs.getString("status"));
                    });
        }
        return result;
    }

    /** SELECT ... FOR SHARE: blocks concurrent {@link #apply} of the same device until commit. */
    public Optional<String> lockStatus(UUID deviceId) {
        return jdbc.query("SELECT status FROM device_projection WHERE device_id = :id FOR SHARE",
                new MapSqlParameterSource("id", deviceId), (rs, i) -> rs.getString(1)).stream().findFirst();
    }

    public boolean canAccess(CurrentUser user, UUID deviceId) {
        if (user.isAdmin()) {
            return true;
        }
        Boolean allowed = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM (" + DeviceAccessSql.ACCESSIBLE_DEVICE_IDS + ") a WHERE a.device_id = :id)",
                params(user).addValue("id", deviceId),
                Boolean.class);
        return Boolean.TRUE.equals(allowed);
    }

    /** Write access to device-scoped configuration: ADMIN, or a CUSTOMER of the owning organization. */
    public boolean canManage(CurrentUser user, UUID deviceId) {
        if (user.isAdmin()) {
            return true;
        }
        if (user.customerOrgId() == null || !user.hasRole(Roles.CUSTOMER)) {
            return false;
        }
        Boolean owner = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM device_projection WHERE device_id = :id AND customer_org_id = :orgId)",
                new MapSqlParameterSource().addValue("orgId", user.customerOrgId()).addValue("id", deviceId),
                Boolean.class);
        return Boolean.TRUE.equals(owner);
    }

    /** Parameters expected by {@link DeviceAccessSql#ACCESSIBLE_DEVICE_IDS}. */
    public static MapSqlParameterSource params(CurrentUser user) {
        UUID orgId = user.hasRole(Roles.CUSTOMER) ? user.customerOrgId() : null;
        return new MapSqlParameterSource()
                .addValue("orgId", orgId, Types.OTHER)
                .addValue("userId", user.id());
    }

    /**
     * Throws 404 (not 403) when the caller may not see the device: we do not reveal that a device
     * id exists to someone who has no access to it.
     */
    public void checkAccess(CurrentUser user, UUID deviceId) {
        if (!canAccess(user, deviceId)) {
            throw new NotFoundException("Device", deviceId);
        }
    }
}
