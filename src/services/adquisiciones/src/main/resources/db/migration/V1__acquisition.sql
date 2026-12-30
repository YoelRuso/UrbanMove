-- Compra de uno o varios recursos iguales (docs/02-servicios/adquisiciones.md).
CREATE TABLE acquisition (
    id               UUID          PRIMARY KEY,
    resource_type    VARCHAR(20)   NOT NULL CHECK (resource_type IN ('BIKE', 'SCOOTER')),
    model            VARCHAR(100)  NOT NULL,
    initial_zone_id  UUID          NOT NULL,
    purchased_at     TIMESTAMPTZ   NOT NULL,
    registered_by    UUID          NOT NULL,
    registered_at    TIMESTAMPTZ   NOT NULL
);

CREATE INDEX acquisition_registered ON acquisition (registered_at DESC, id);

-- Un identificador por recurso comprado: es el que usan después todos los servicios.
CREATE TABLE acquired_resource (
    resource_id     UUID     PRIMARY KEY,
    acquisition_id  UUID     NOT NULL REFERENCES acquisition (id),
    position        INTEGER  NOT NULL,
    UNIQUE (acquisition_id, position)
);
