-- Activos de la flota (docs/02-servicios/inventario-de-recursos.md). Solo los da de alta VehiclePurchased.
-- administrative_status es independiente del estado operativo, que es de Disponibilidad (ADR 0005).
CREATE TABLE asset (
    id                     UUID          PRIMARY KEY,
    type                   VARCHAR(16)   NOT NULL CHECK (type IN ('BIKE', 'SCOOTER')),
    model                  TEXT          NOT NULL CHECK (length(trim(model)) > 0),
    purchased_at           TIMESTAMPTZ   NOT NULL,
    administrative_status  VARCHAR(16)   NOT NULL CHECK (administrative_status IN ('ACTIVE')),
    registered_at          TIMESTAMPTZ   NOT NULL
);

-- El listado filtra por tipo y estado y ordena por fecha de compra.
CREATE INDEX asset_type_status_purchased ON asset (type, administrative_status, purchased_at DESC);

-- Idempotencia del consumidor (ADR 0002): un eventId ya tratado se descarta.
CREATE TABLE processed_event (
    event_id      UUID          PRIMARY KEY,
    event_type    VARCHAR(100)  NOT NULL,
    processed_at  TIMESTAMPTZ   NOT NULL
);
