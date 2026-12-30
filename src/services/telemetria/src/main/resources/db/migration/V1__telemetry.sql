-- Telemetría por recurso: batería, última zona, distancia y usos desde la última revisión.
CREATE TABLE vehicle_telemetry (
    resource_id                UUID         PRIMARY KEY,
    battery_percent            INTEGER      NOT NULL CHECK (battery_percent BETWEEN 0 AND 100),
    current_zone_id            UUID         NOT NULL,
    accumulated_distance       BIGINT       NOT NULL,
    uses_since_last_inspection INTEGER      NOT NULL,
    last_updated               TIMESTAMPTZ  NOT NULL,
    last_recharged_at          TIMESTAMPTZ,
    last_inspected_at          TIMESTAMPTZ,
    version                    BIGINT       NOT NULL
);

-- Consulta de los recursos con batería baja.
CREATE INDEX vehicle_telemetry_battery ON vehicle_telemetry (battery_percent, resource_id);
