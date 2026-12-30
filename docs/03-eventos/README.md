---
tipo: evento
estado: borrador
responsable: PENDIENTE
---

# Catálogo de eventos de dominio (§6)

La arquitectura emite eventos de dominio. Alimentan procesos asíncronos, Lambdas, el
historial, el Data Lake y los data marts. Todos los eventos llevan el
[sobre común](sobre-comun.md). Las normas de diseño y versionado están en
[06-estandares/eventos.md](../06-estandares/eventos.md).

La documentación de eventos del entregable debe incluir **nombre, productor, consumidores y
esquema mínimo** (§13.6).

| Evento | Uso esperado (§6) | Productor | Consumidores | Esquema (payload) |
|---|---|---|---|---|
| `UserRegistered` | Alta de usuario y creación de perfil. | [Identidad](../02-servicios/identidad.md) | [Perfiles](../02-servicios/perfiles-de-usuario.md) | [contrato](contratos-de-eventos.md) |
| `VehiclePurchased` | Incorporación de una bicicleta o patinete nuevo. | [Adquisiciones](../02-servicios/adquisiciones.md) | [Inventario](../02-servicios/inventario-de-recursos.md), [Disponibilidad](../02-servicios/disponibilidad.md) | [contrato](contratos-de-eventos.md) |
| `VehicleReserved` | Reserva creada sobre un recurso disponible. | [Reservas](../02-servicios/reservas.md) | [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `ReservationCancelled` | Reserva cancelada por el usuario. | [Reservas](../02-servicios/reservas.md) | [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `ReservationExpired` | Reserva liberada automáticamente por timeout. | [Reservas](../02-servicios/reservas.md) | [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `RideStarted` | Inicio de uso de un recurso. | [Viajes](../02-servicios/viajes.md) | [Reservas](../02-servicios/reservas.md), [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `RideFinished` | Finalización del viaje y liberación o cambio de estado del recurso. | [Viajes](../02-servicios/viajes.md) | [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md), [Telemetría](../02-servicios/bateria-y-telemetria.md) (si se implementa) | [contrato](contratos-de-eventos.md) |
| `VehicleBatteryLow` | Detección de batería baja. | [Telemetría](../02-servicios/bateria-y-telemetria.md) o la Lambda de detección (PENDIENTE) | [Disponibilidad](../02-servicios/disponibilidad.md), [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | [contrato](contratos-de-eventos.md) |
| `VehicleWithdrawnForMaintenance` | Recurso retirado por mantenimiento. | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `VehicleReturnedToService` | Recurso vuelve a estar disponible. | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | [Disponibilidad](../02-servicios/disponibilidad.md), [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `DemandHotspotDetected` | Zona con demanda superior a la disponibilidad. | Analítica o la Lambda de recolocación (PENDIENTE) | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) | [contrato](contratos-de-eventos.md) |
| `RelocationOrderCreated` | Orden creada para mover recursos entre zonas. | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) | [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |
| `RelocationOrderCompleted` | Orden completada por el equipo de mantenimiento. | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) | [Historial](../02-servicios/historial.md) | [contrato](contratos-de-eventos.md) |

Además, la Lambda de ingesta analítica consume todos los eventos. El catálogo, el payload mínimo de
cada evento, el formato del contrato (JSON Schema en `src/contracts/events/`) y los nombres de
tópicos y colas están acordados en [contratos-de-eventos.md](contratos-de-eventos.md). El bus es SNS +
SQS, con un tópico por dominio productor y una cola con DLQ por consumidor
([ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)). Si cambia un productor o un consumidor,
se actualizan esta tabla, el contrato y las fichas afectadas en el mismo cambio.

Los eventos `IncidentReported`, `MaintenanceRequired`, `MaintenanceOrderCreated`, `MaintenanceOrderCancelled`,
`MaintenanceTaskStarted`, `MaintenanceTaskFinished` y `VehicleRelocated` son una propuesta con contrato e
implementación, pendiente de que el grupo la confirme: [propuesta-operaciones.md](../10-equipo/propuesta-operaciones.md). También propone el productor de los dos eventos siguientes.

> PENDIENTE: decidir el productor de `VehicleBatteryLow` (Telemetría o la Lambda de detección) y el de `DemandHotspotDetected` (analítica o la Lambda de recolocación).

## Eventos que faltan en el catálogo del enunciado

El catálogo de §6 no cubre algunas situaciones que el enunciado sí describe:

- Confirmación de reserva (§3.1, §4.3). Acordado: no se crea en la versión 1, porque nadie la
  consume.
- Creación y cambios de estado de órdenes de mantenimiento (§3.2, §11.2).
- Incidencias registradas (§4.1).
- Transiciones a `CHARGING`, `REPAIRING`, `READY_FOR_SERVICE` y `RETIRED` (§5).
- Estados asignada y en curso de las órdenes de recolocación (§3.2).
- Baja lógica de un perfil (§4.1).

> PENDIENTE: decidir qué otros eventos adicionales se crean. Si se crea alguno, añadirlo a esta tabla.

## Relacionado

- [sobre-comun.md](sobre-comun.md)
- [contratos-de-eventos.md](contratos-de-eventos.md)
- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [ingesta-analitica.md](../04-lambdas/ingesta-analitica.md)
