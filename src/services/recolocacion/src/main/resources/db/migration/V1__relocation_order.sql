CREATE TABLE relocation_order (
    id             UUID         PRIMARY KEY,
    from_zone_id   UUID         NOT NULL,
    to_zone_id     UUID         NOT NULL,
    resource_type  VARCHAR(20)  NOT NULL CHECK (resource_type IN ('BIKE', 'SCOOTER')),
    quantity       INTEGER      NOT NULL CHECK (quantity > 0),
    status         VARCHAR(20)  NOT NULL CHECK (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    origin         VARCHAR(20)  NOT NULL CHECK (origin IN ('MANUAL', 'DEMAND')),
    assignee_id    UUID,
    created_at     TIMESTAMPTZ  NOT NULL,
    started_at     TIMESTAMPTZ,
    closed_at      TIMESTAMPTZ,
    CHECK (from_zone_id <> to_zone_id)
);

-- La misma restricción arbitra entre peticiones manuales y avisos de demanda concurrentes.
CREATE UNIQUE INDEX relocation_order_active ON relocation_order (to_zone_id, resource_type)
    WHERE status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS');

CREATE INDEX relocation_order_created ON relocation_order (created_at DESC, id);

-- Un recurso puede volver a trasladarse en otra orden.
CREATE TABLE relocated_resource (
    order_id     UUID     NOT NULL REFERENCES relocation_order (id),
    resource_id  UUID     NOT NULL,
    position     INTEGER  NOT NULL,
    PRIMARY KEY (order_id, resource_id),
    UNIQUE (order_id, position)
);
