-- Modelo del viaje acordado el 4 de diciembre de 2026 (docs/02-servicios/apis-de-servicios.md).
CREATE TABLE ride (
    id                   UUID           PRIMARY KEY,
    user_id              UUID           NOT NULL,
    resource_id          UUID           NOT NULL,
    reservation_id       UUID,
    status               VARCHAR(20)    NOT NULL CHECK (status IN ('IN_PROGRESS', 'FINISHED')),
    origin_zone_id       UUID           NOT NULL,
    destination_zone_id  UUID,
    started_at           TIMESTAMPTZ    NOT NULL,
    finished_at          TIMESTAMPTZ,
    duration_seconds     BIGINT         CHECK (duration_seconds >= 0),
    cost_amount          NUMERIC(10, 2) CHECK (cost_amount >= 0),
    cost_currency        CHAR(3),
    -- Un viaje terminado tiene todos los datos del final; uno en curso, ninguno.
    CHECK ((status = 'IN_PROGRESS' AND destination_zone_id IS NULL AND finished_at IS NULL
                AND duration_seconds IS NULL AND cost_amount IS NULL AND cost_currency IS NULL)
        OR (status = 'FINISHED' AND destination_zone_id IS NOT NULL AND finished_at IS NOT NULL
                AND duration_seconds IS NOT NULL AND cost_amount IS NOT NULL AND cost_currency IS NOT NULL))
);

-- Un recurso no puede estar en dos viajes a la vez: la base rechaza el segundo (§7.2, varias réplicas).
CREATE UNIQUE INDEX ride_one_in_progress_per_resource ON ride (resource_id) WHERE status = 'IN_PROGRESS';
-- Una reserva solo sirve para un viaje, aunque Reservas aún no la haya marcado como USED.
CREATE UNIQUE INDEX ride_one_per_reservation ON ride (reservation_id) WHERE reservation_id IS NOT NULL;
-- El listado filtra por usuario y estado y ordena del más reciente al más antiguo.
CREATE INDEX ride_user_started ON ride (user_id, started_at DESC);

-- Idempotency-Key al iniciar un viaje (docs/06-estandares/api.md): la misma clave del mismo usuario devuelve
-- el viaje que ya inició.
CREATE TABLE idempotency_key (
    user_id     UUID          NOT NULL,
    idem_key    VARCHAR(200)  NOT NULL,
    ride_id     UUID          NOT NULL REFERENCES ride (id),
    created_at  TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (user_id, idem_key)
);

-- Outbox transaccional (ADR 0002): el mensaje completo con el sobre común, listo para que el relay lo
-- publique en SNS.
CREATE TABLE outbox (
    id              UUID          PRIMARY KEY,
    type            VARCHAR(100)  NOT NULL,
    ride_id         UUID          NOT NULL,
    occurred_at     TIMESTAMPTZ   NOT NULL,
    correlation_id  UUID          NOT NULL,
    schema_version  INTEGER       NOT NULL,
    envelope        JSONB         NOT NULL,
    published_at    TIMESTAMPTZ
);

CREATE INDEX outbox_pending ON outbox (occurred_at) WHERE published_at IS NULL;
