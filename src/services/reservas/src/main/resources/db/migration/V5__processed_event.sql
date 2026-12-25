-- Idempotencia del consumidor de eventos (ADR 0002): un eventId ya tratado se descarta.
CREATE TABLE processed_event (
    event_id      UUID          PRIMARY KEY,
    event_type    VARCHAR(100)  NOT NULL,
    processed_at  TIMESTAMPTZ   NOT NULL
);
