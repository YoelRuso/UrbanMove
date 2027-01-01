---
tipo: lambda
estado: borrador
responsable: Oussama
---

# Lambda: Detección de mantenimiento

**Obligatoria:** PENDIENTE (ver [README](README.md)).

Código en `src/lambdas/deteccion-mantenimiento/` y Terraform en `src/infra/local/lambda-deteccion.tf`.

## Qué hace (§4.3)

Avisa cuando un recurso queda con batería baja, avería o demasiados usos desde la última revisión. La orden
la abre [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) al recibir el aviso.

## Disparador y entrada

Tres colas SQS, una por productor:

| Cola | Evento | Qué hace |
|---|---|---|
| `deteccion-viajes-queue` | `RideFinished` | Apunta el viaje y comprueba los umbrales |
| `deteccion-incidencias-queue` | `IncidentReported` | Avisa si es avería, vandalismo o bloqueo |
| `deteccion-mantenimiento-queue` | `MaintenanceTaskFinished` | Recargar pone a cero los minutos; reparar o revisar, los usos |
| `deteccion-mantenimiento-queue` | `VehicleReturnedToService`, `MaintenanceOrderCancelled` | Permite volver a avisar sobre ese recurso |

Los demás eventos de esas colas se ignoran.

## Salida y efectos

Publica en `urbanmove-deteccion-events`, con `source` `lambda-deteccion` y la correlación del evento que lo causa:

- `VehicleBatteryLow`, con el porcentaje estimado.
- `MaintenanceRequired`, con motivo `EXCESSIVE_USE` o `BREAKDOWN` (este, con su `incidentId`).

Publica eventos en vez de llamar a la API: si Mantenimiento está caído, el aviso espera en su cola, y la Lambda
no necesita un token.

## Parámetros

| Variable | Por defecto | Qué es |
|---|---|---|
| `ESTIMATE_BATTERY` | `true` | `false` el día que [Telemetría](../02-servicios/bateria-y-telemetria.md) mida la batería |
| `BATTERY_DRAIN_PER_MINUTE` | 1 | Puntos de batería que gasta un minuto de viaje |
| `LOW_BATTERY_PERCENT` | 20 | Avisa con este porcentaje o menos |
| `MAX_RIDES_SINCE_REVIEW` | 50 | Avisa con este número de viajes |

**La batería es una estimación**: 100 menos los minutos de viaje desde la última recarga. También se aplica a
las bicicletas, porque `RideFinished` no trae el tipo de recurso.

## Estado

Tabla de DynamoDB `deteccion-mantenimiento`, con clave `resourceId` y, dentro de cada recurso, un elemento por
hecho: `RIDE#`, `RECHARGE#`, `REVIEW#`, `RETURN#`, `CANCEL#` o `NOTICE#`, seguido de su fecha. No hay contadores: en cada evento
se leen los hechos y se calculan los minutos desde la última recarga y los viajes desde la última revisión. Caducan
al año.

Es DynamoDB y no PostgreSQL porque solo hay lecturas y escrituras por clave, y porque así la Lambda no abre
conexiones a una base de datos en cada ejecución.

## Idempotencia y errores

- **Repetidos:** el mismo evento escribe el mismo elemento. Un viaje repetido no cuenta dos veces.
- **Desordenados:** SQS no garantiza el orden. Como se compara la fecha del hecho y no la de llegada, una recarga que
  llega tarde no borra los viajes posteriores. Con contadores sí pasaba.
- Se avisa una vez por necesidad desde la última vuelta al servicio o la última orden cancelada, y solo si se ha usado
  después. Cancelar no pone a cero los minutos ni los usos. El `eventId` del aviso sale del recurso, la necesidad y ese
  cierre: si se publica dos veces, Mantenimiento descarta la segunda.
- Cada `NOTICE#` guarda en `lastRide` el último viaje que tuvo en cuenta. Si una cancelación llega después que un viaje
  posterior a ella, ese viaje ya provocó el aviso y no se repite. Sin ese dato se abría una segunda orden. Queda un
  caso: si las dos se procesan a la vez, antes de guardar el `NOTICE#`, salen dos avisos.
- Si SNS o DynamoDB fallan, solo se reintenta ese mensaje (`ReportBatchItemFailures`). A la tercera, a la DLQ.
- Una incidencia `MISSING` u `OTHER` no abre orden: no se puede retirar lo que no aparece. La ve una persona.

Decidido por Oussama, como responsable, el 29 de diciembre de 2026. Quién publica `VehicleBatteryLow` afecta al
grupo y está en la [propuesta](../10-equipo/propuesta-operaciones.md).

## Pruebas

```bash
cd src/lambdas/deteccion-mantenimiento
python -m pytest
```

## Relacionado

- [flujo-mantenimiento.md](../09-flujos/flujo-mantenimiento.md)
- [incidencias.md](../02-servicios/incidencias.md)
