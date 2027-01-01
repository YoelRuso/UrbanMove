---
tipo: equipo
estado: borrador
responsable: Oussama
---

# Propuesta: mantenimiento, recolocación e incidencias

Propuesta de Oussama del 29 de diciembre de 2026 para cerrar lo que el acuerdo del 4 de diciembre dejó
abierto. Lo que solo afecta a sus servicios ya está implementado. **Lo que afecta a Joel o a Sergio lo tiene
que confirmar el grupo**; hasta entonces, sus servicios no cambian.

## Eventos nuevos

Todos usan el [sobre común](../03-eventos/sobre-comun.md) y tienen su JSON Schema en
[src/contracts/events](../../src/contracts/README.md).

| Evento | Productor | Consumidores | Payload mínimo |
|---|---|---|---|
| `IncidentReported` | Incidencias | Lambda de detección, Historial | `incidentId`, `resourceId`, `type` |
| `MaintenanceRequired` | Lambda de detección | Órdenes de mantenimiento | `resourceId`, `reason` |
| `MaintenanceOrderCreated` | Órdenes de mantenimiento | Historial | `maintenanceOrderId`, `resourceId`, `type`, `reason` |
| `MaintenanceOrderCancelled` | Órdenes de mantenimiento | Disponibilidad, Lambda de detección, Historial | `maintenanceOrderId`, `resourceId` |
| `MaintenanceTaskStarted` | Órdenes de mantenimiento | Disponibilidad, Historial | `maintenanceOrderId`, `resourceId`, `taskType` |
| `MaintenanceTaskFinished` | Órdenes de mantenimiento | Disponibilidad, Historial, Lambda de detección | `maintenanceOrderId`, `resourceId`, `taskType` |
| `VehicleRelocated` | Órdenes de recolocación | Disponibilidad, Historial | `resourceId`, `orderId`, `fromZoneId`, `toZoneId` |

`VehicleRelocated` va por recurso, no por orden, porque Disponibilidad guarda la zona de cada recurso. Sin
él, los recursos movidos seguirían figurando en la zona antigua.

`MaintenanceOrderCancelled` hace falta porque una orden por batería baja deja el recurso en `LOW_BATTERY`: si se
cancela y nadie se entera, se queda así y la Lambda no vuelve a avisar de su batería.

`MaintenanceOrderCreated` lleva además `incidentId`, opcional, si la orden viene de una incidencia.

Campos opcionales añadidos a eventos que ya existían. No suben la versión, porque un consumidor ignora lo
que no conoce:

- `DemandHotspotDetected`: `resourceType`, `suggestedFromZoneId` y `suggestedQuantity`. Sin ellos no se puede
  crear la orden, que exige origen, tipo y cantidad.
- `RelocationOrderCompleted`: `fromZoneId` y `resourceType`.

## Quién publica los dos eventos que estaban por decidir

Joel está de acuerdo (29 de diciembre de 2026).

> PENDIENTE: que Sergio lo confirme. Entonces se quitan los `PENDIENTE` del catálogo y se anota en
> [acuerdos.md](acuerdos.md).

| Evento | Propuesta | Por qué |
|---|---|---|
| `VehicleBatteryLow` | La Lambda de detección, estimando la batería por los minutos de viaje | No hay Telemetría. Se desactiva con una variable el día que exista |
| `DemandHotspotDetected` | La Lambda de recolocación, al actualizarse el data mart de demanda | La regla queda en un solo sitio y Analítica no depende de ella |

## Transiciones que acepta Disponibilidad

| Evento | Desde | Hacia |
|---|---|---|
| `VehicleBatteryLow` | `AVAILABLE` | `LOW_BATTERY` |
| `VehicleWithdrawnForMaintenance` | `AVAILABLE`, `LOW_BATTERY`, `RESERVED` | `WITHDRAWN` |
| `MaintenanceTaskStarted` con `RECHARGE` | `WITHDRAWN`, `READY_FOR_SERVICE` | `CHARGING` |
| `MaintenanceTaskStarted` con `REPAIR` o `INSPECTION` | `WITHDRAWN`, `READY_FOR_SERVICE` | `REPAIRING` |
| `MaintenanceTaskFinished` | `CHARGING`, `REPAIRING` | `READY_FOR_SERVICE` |
| `VehicleReturnedToService` | `READY_FOR_SERVICE` | `AVAILABLE`, en `zoneId` |
| `MaintenanceOrderCancelled` | `LOW_BATTERY` | `AVAILABLE` |
| `VehicleRelocated` | `AVAILABLE`, `RESERVED`, `LOW_BATTERY` | El mismo; solo cambia la zona a `toZoneId` |

Joel las acepta, como responsable de Disponibilidad, y están implementadas. Ha añadido dos estados de
origen: `RESERVED` en la retirada (se explica abajo) y `LOW_BATTERY` en `VehicleRelocated`, para que un
recurso con poca batería que se mueve no siga figurando en la zona antigua.

- `VehicleBatteryLow` puede llegar antes que el `RideFinished` que lo provocó: si el recurso sigue `IN_USE`, se
  reintenta. En los demás estados se ignora, sin error.
- `MaintenanceOrderCancelled` se ignora si el recurso no está en `LOW_BATTERY`: también se publica al cancelar una
  orden por avería o por uso, que no cambian el estado del recurso hasta que se retira.
- Colas: `disponibilidad-mantenimiento-queue`, `disponibilidad-deteccion-queue` y
  `disponibilidad-recolocacion-queue`.

> PENDIENTE: la baja definitiva (`RETIRED`) sigue sin evento. No la usa ningún flujo de la demostración.

## Retirar solo un recurso libre

Antes de retirar, Mantenimiento consulta `GET /api/v1/availability/{resourceId}` con el token del operario:

| Respuesta de Disponibilidad | Resultado de `withdraw` |
|---|---|
| `AVAILABLE` o `LOW_BATTERY` | Se retira |
| `RESERVED`, `IN_USE` o cualquier otro estado | 409 `RESOURCE_BUSY`. La orden sigue en `OPEN` |
| 404 | 404 `RESOURCE_NOT_FOUND`. La orden sigue en `OPEN` |
| No responde, o responde con un error | 503 `AVAILABILITY_UNREACHABLE`. Se puede reintentar |

La consulta no bloquea el recurso: si alguien lo reserva entre la consulta y la llegada de
`VehicleWithdrawnForMaintenance`, Disponibilidad lo recibirá en `RESERVED`.

Decidido por Joel: en ese caso acepta la retirada e ignora después la cancelación o la caducidad de esa reserva. Si
la rechazara, el evento acabaría en la DLQ y el recurso volvería a `AVAILABLE` estando en el taller. En `IN_USE` sí
la rechaza, porque el recurso está en la calle.

## Repetir una `Idempotency-Key` con otros datos

Da 409 `IDEMPOTENCY_KEY_CONFLICT` en Adquisiciones, Mantenimiento, Recolocación e Incidencias, igual que en
Reservas. Con los mismos datos se devuelve la respuesta original.

## Qué tendría que hacer cada uno

| Quién | Qué | Si no se hace |
|---|---|---|
| Joel | Fusionar [#44](https://github.com/YoelRuso/UrbanMove/pull/44): valida el JWT, admite CORS y deja a `MAINTENANCE` y `ADMIN` consultar un recurso | Mantenimiento no puede retirar nada: la consulta da 503 |
| Sergio | Escribir el data mart de demanda con el formato que describe [recolocacion.md](../04-lambdas/recolocacion.md) | La Lambda no se dispara. Mientras tanto se prueba con datos de ejemplo |
| Sergio | Decidir qué eventos nuevos guarda Historial | Faltarán incidencias y tareas en el historial |
| Los tres | Decidir cómo obtiene una Lambda un token `SYSTEM` | No bloquea estas dos Lambdas: publican eventos y no llaman a ninguna API |

## Relacionado

- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)
- [acuerdos.md](acuerdos.md)
