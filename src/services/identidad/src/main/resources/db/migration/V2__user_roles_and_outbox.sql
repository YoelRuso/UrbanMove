-- Contratos del 4 de diciembre de 2026 (docs/02-servicios/apis-de-servicios.md): una cuenta puede tener varios
-- roles, así que pasan de una columna a su propia tabla.
CREATE TABLE user_role (
    user_id  UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role     VARCHAR(30)  NOT NULL CHECK (role IN ('USER', 'MAINTENANCE', 'ADMIN')),
    PRIMARY KEY (user_id, role)
);

INSERT INTO user_role (user_id, role) SELECT id, role FROM users;

ALTER TABLE users DROP COLUMN role;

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
