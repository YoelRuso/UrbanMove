-- Idempotency-Key al crear (docs/06-estandares/api.md): la misma clave del mismo usuario devuelve lo que ya creó.
CREATE TABLE idempotency_key (
    user_id     UUID          NOT NULL,
    idem_key    VARCHAR(200)  NOT NULL,
    created_id  UUID          NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (user_id, idem_key)
);

-- Eventos ya tratados: SQS puede entregar un mensaje más de una vez (docs/06-estandares/eventos.md).
CREATE TABLE processed_event (
    event_id      UUID          PRIMARY KEY,
    event_type    VARCHAR(100)  NOT NULL,
    processed_at  TIMESTAMPTZ   NOT NULL
);

-- Outbox transaccional (ADR 0002): el mensaje completo con el sobre común, listo para que el relay lo
-- publique en SNS.
CREATE TABLE outbox (
    id              UUID          PRIMARY KEY,
    type            VARCHAR(100)  NOT NULL,
    aggregate_id    UUID          NOT NULL,
    occurred_at     TIMESTAMPTZ   NOT NULL,
    correlation_id  UUID          NOT NULL,
    schema_version  INTEGER       NOT NULL,
    envelope        JSONB         NOT NULL,
    published_at    TIMESTAMPTZ
);

CREATE INDEX outbox_pending ON outbox (occurred_at) WHERE published_at IS NULL;
