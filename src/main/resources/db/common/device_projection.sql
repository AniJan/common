-- Reference DDL for DeviceProjectionStore. Copy into the consuming service's own Flyway migration
-- (each service owns its schema; a library must not run migrations behind its back).
CREATE TABLE device_projection (
    device_id       UUID PRIMARY KEY,
    status          VARCHAR(16) NOT NULL,
    customer_org_id UUID,                     -- owning customer organization
    version         BIGINT      NOT NULL
);
CREATE INDEX device_projection_org_idx ON device_projection (customer_org_id);

CREATE TABLE device_projection_technician (
    device_id     UUID NOT NULL REFERENCES device_projection (device_id) ON DELETE CASCADE,
    technician_id UUID NOT NULL,
    PRIMARY KEY (device_id, technician_id)
);
CREATE INDEX device_projection_technician_tech_idx ON device_projection_technician (technician_id);
