-- Incidencia que originó la orden, si vino de una (docs/02-servicios/ordenes-de-mantenimiento.md). Es de otro servicio:
-- se guarda solo su identificador, sin clave ajena.
ALTER TABLE maintenance_order ADD COLUMN incident_id UUID;
