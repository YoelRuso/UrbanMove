-- Contratos acordados el 4 de diciembre de 2026 (docs/10-equipo/contratos-compartidos.md).
-- Si la base local tiene filas anteriores (zonas que no son UUID, outbox sin sobre), hay que recrearla
-- con docker compose down -v.

-- Los identificadores de zona son UUID, como todos los acordados.
ALTER TABLE reservation
    ALTER COLUMN zone_id TYPE UUID USING zone_id::uuid;

-- El outbox guarda el mensaje completo con el sobre común (src/contracts/events/envelope.v1.json),
-- listo para que el relay lo publique sin volver a leer la reserva.
ALTER TABLE outbox
    ADD COLUMN correlation_id  UUID     NOT NULL,
    ADD COLUMN schema_version  INTEGER  NOT NULL,
    ADD COLUMN envelope        JSONB    NOT NULL;
