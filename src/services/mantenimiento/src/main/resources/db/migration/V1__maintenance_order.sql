-- Orden de mantenimiento de un recurso (docs/02-servicios/ordenes-de-mantenimiento.md).
CREATE TABLE maintenance_order (
    id              UUID         PRIMARY KEY,
    resource_id     UUID         NOT NULL,
    type            VARCHAR(20)  NOT NULL CHECK (type IN ('RECHARGE', 'REPAIR', 'INSPECTION')),
    reason          VARCHAR(20)  NOT NULL CHECK (reason IN ('LOW_BATTERY', 'BREAKDOWN', 'EXCESSIVE_USE', 'MANUAL')),
    status          VARCHAR(20)  NOT NULL CHECK (status IN ('OPEN', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    assignee_id     UUID,
    return_zone_id  UUID,
    created_at      TIMESTAMPTZ  NOT NULL,
    withdrawn_at    TIMESTAMPTZ,
    closed_at       TIMESTAMPTZ,
    -- Bloqueo optimista: cada cambio exige la versión que leyó y la aumenta.
    version         INTEGER      NOT NULL DEFAULT 0,
    -- Un recurso en el taller o ya devuelto tiene fecha de retirada; solo el devuelto tiene zona de vuelta.
    CHECK ((status IN ('IN_PROGRESS', 'COMPLETED')) = (withdrawn_at IS NOT NULL)),
    CHECK ((status = 'COMPLETED') = (return_zone_id IS NOT NULL)),
    CHECK ((status IN ('COMPLETED', 'CANCELLED')) = (closed_at IS NOT NULL))
);

-- Un recurso tiene como mucho una orden activa, aunque dos réplicas intenten abrirla a la vez (§7.2).
CREATE UNIQUE INDEX maintenance_order_one_active_per_resource ON maintenance_order (resource_id)
    WHERE status IN ('OPEN', 'IN_PROGRESS');
CREATE INDEX maintenance_order_created ON maintenance_order (created_at DESC, id);

CREATE TABLE maintenance_task (
    id            UUID          PRIMARY KEY,
    order_id      UUID          NOT NULL REFERENCES maintenance_order (id),
    type          VARCHAR(20)   NOT NULL CHECK (type IN ('RECHARGE', 'REPAIR', 'INSPECTION')),
    performed_by  UUID          NOT NULL,
    started_at    TIMESTAMPTZ   NOT NULL,
    finished_at   TIMESTAMPTZ   CHECK (finished_at >= started_at),
    notes         VARCHAR(500)
);

CREATE INDEX maintenance_task_order ON maintenance_task (order_id, started_at);
-- Una sola tarea en curso por orden.
CREATE UNIQUE INDEX maintenance_task_one_running ON maintenance_task (order_id) WHERE finished_at IS NULL;
