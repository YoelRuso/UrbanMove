-- Esquema provisional: el modelo de datos de la reserva sigue PENDIENTE (ficha de Reservas, §3).

CREATE TABLE reservation (
    id           UUID         PRIMARY KEY,
    user_id      UUID         NOT NULL,
    resource_id  UUID         NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    expires_at   TIMESTAMPTZ  NOT NULL
);

CREATE TABLE outbox (
    id              UUID          PRIMARY KEY,
    type            VARCHAR(100)  NOT NULL,
    reservation_id  UUID          NOT NULL,
    occurred_at     TIMESTAMPTZ   NOT NULL,
    published_at    TIMESTAMPTZ
);

CREATE INDEX outbox_pending ON outbox (occurred_at) WHERE published_at IS NULL;
