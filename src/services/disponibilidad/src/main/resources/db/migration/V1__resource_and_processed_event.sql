-- Proyección del estado operativo de cada recurso (ADR 0005). Solo la escriben los eventos.
-- version permite actualizaciones condicionales: dos eventos del mismo recurso a la vez no se pisan.
CREATE TABLE resource (
    id          UUID         PRIMARY KEY,
    type        VARCHAR(16)  NOT NULL CHECK (type IN ('BIKE', 'SCOOTER')),
    zone_id     UUID         NOT NULL,
    state       VARCHAR(32)  NOT NULL CHECK (state IN ('AVAILABLE', 'RESERVED', 'IN_USE', 'LOW_BATTERY',
                                 'WITHDRAWN', 'CHARGING', 'REPAIRING', 'READY_FOR_SERVICE', 'RETIRED')),
    version     BIGINT       NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL
);

-- El listado de reservables filtra por estado y, opcionalmente, por zona y tipo.
CREATE INDEX resource_state_zone_type ON resource (state, zone_id, type);

-- Idempotencia del consumidor (ADR 0002): un eventId ya tratado se descarta.
CREATE TABLE processed_event (
    event_id      UUID          PRIMARY KEY,
    event_type    VARCHAR(100)  NOT NULL,
    processed_at  TIMESTAMPTZ   NOT NULL
);
