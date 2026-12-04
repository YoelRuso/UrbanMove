-- API de Reservas según la propuesta de Joel (docs/02-servicios/apis-de-servicios-propuestas.md).
-- zone_id es NOT NULL: si la base local tiene filas del spike, hay que recrearla (docker compose down -v).

ALTER TABLE reservation
    ADD COLUMN zone_id       VARCHAR(64)  NOT NULL,
    ADD COLUMN confirmed_at  TIMESTAMPTZ,
    ADD COLUMN cancelled_at  TIMESTAMPTZ;

-- Contra la doble reserva: como mucho una reserva activa por recurso. La base rechaza la segunda
-- aunque lleguen dos peticiones a la vez a réplicas distintas del servicio.
CREATE UNIQUE INDEX reservation_active_resource
    ON reservation (resource_id)
    WHERE status IN ('CREATED', 'CONFIRMED');

-- Para la expiración: reservas CREATED ordenadas por vencimiento.
CREATE INDEX reservation_due ON reservation (expires_at) WHERE status = 'CREATED';

-- Para listar las reservas de un usuario, de la más reciente a la más antigua.
CREATE INDEX reservation_user_created ON reservation (user_id, created_at DESC);
