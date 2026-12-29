-- Idempotency-Key al crear una reserva (docs/06-estandares/api.md): la misma clave del mismo usuario
-- devuelve la reserva que ya creó, en lugar de intentar otra.
CREATE TABLE idempotency_key (
    user_id         UUID          NOT NULL,
    idem_key        VARCHAR(200)  NOT NULL,
    reservation_id  UUID          NOT NULL REFERENCES reservation (id),
    created_at      TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (user_id, idem_key)
);
