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
| `MaintenanceTaskStarted` | Órdenes de mantenimiento | Disponibilidad, Historial | `maintenanceOrderId`, `resourceId`, `taskType` |
| `MaintenanceTaskFinished` | Órdenes de mantenimiento | Disponibilidad, Historial, Lambda de detección | `maintenanceOrderId`, `resourceId`, `taskType` |
| `VehicleRelocated` | Órdenes de recolocación | Disponibilidad, Historial | `resourceId`, `orderId`, `fromZoneId`, `toZoneId` |

`VehicleRelocated` va por recurso, no por orden, porque Disponibilidad guarda la zona de cada recurso. Sin
él, los recursos movidos seguirían figurando en la zona antigua.

Campos opcionales añadidos a eventos que ya existían. No suben la versión, porque un consumidor ignora lo
que no conoce:

- `DemandHotspotDetected`: `resourceType`, `suggestedFromZoneId` y `suggestedQuantity`. Sin ellos no se puede
  crear la orden, que exige origen, tipo y cantidad.
- `RelocationOrderCompleted`: `fromZoneId` y `resourceType`.

## Quién publica los dos eventos que estaban por decidir

| Evento | Propuesta | Por qué |
|---|---|---|
| `VehicleBatteryLow` | La Lambda de detección, estimando la batería por los minutos de viaje | No hay Telemetría. Se desactiva con una variable el día que exista |
| `DemandHotspotDetected` | La Lambda de recolocación, al actualizarse el data mart de demanda | La regla queda en un solo sitio y Analítica no depende de ella |

## Transiciones que tendría que aceptar Disponibilidad

| Evento | Desde | Hacia |
|---|---|---|
| `VehicleBatteryLow` | `AVAILABLE` | `LOW_BATTERY` |
| `VehicleWithdrawnForMaintenance` | `AVAILABLE`, `LOW_BATTERY` | `WITHDRAWN` |
| `MaintenanceTaskStarted` con `RECHARGE` | `WITHDRAWN`, `READY_FOR_SERVICE` | `CHARGING` |
| `MaintenanceTaskStarted` con `REPAIR` o `INSPECTION` | `WITHDRAWN`, `READY_FOR_SERVICE` | `REPAIRING` |
| `MaintenanceTaskFinished` | `CHARGING`, `REPAIRING` | `READY_FOR_SERVICE` |
| `VehicleReturnedToService` | `READY_FOR_SERVICE` | `AVAILABLE`, en `zoneId` |
| `VehicleRelocated` | `AVAILABLE` | `AVAILABLE`, en `toZoneId` |

- Un recurso `RESERVED` o `IN_USE` no se retira: la orden espera a que quede libre. `VehicleBatteryLow` de un
  recurso que ya no está `AVAILABLE` se ignora, sin error.
- Colas: `disponibilidad-mantenimiento-queue`, `disponibilidad-deteccion-queue` y
  `disponibilidad-recolocacion-queue`.

> PENDIENTE: la baja definitiva (`RETIRED`) sigue sin evento. No la usa ningún flujo de la demostración.

## Qué tendría que hacer cada uno

| Quién | Qué | Si no se hace |
|---|---|---|
| Joel | Aceptar esas transiciones y leer esas tres colas en Disponibilidad | Un recurso retirado sigue saliendo como reservable |
| Joel | Validar el JWT en sus servicios. `RequesterResolver` de [Adquisiciones](../02-servicios/adquisiciones.md) sirve de modelo: solo cambian esa clase, una dependencia y dos propiedades | Sus servicios rechazan los tokens de Identidad y solo funcionan con las cabeceras de desarrollo |
| Joel | Ampliar CORS en sus servicios para la app de usuarios | El navegador bloquea las llamadas |
| Sergio | Escribir el data mart de demanda con el formato que describe [recolocacion.md](../04-lambdas/recolocacion.md) | La Lambda no se dispara. Mientras tanto se prueba con datos de ejemplo |
| Sergio | Decidir qué eventos nuevos guarda Historial | Faltarán incidencias y tareas en el historial |
| Los tres | Decidir cómo obtiene una Lambda un token `SYSTEM` | No bloquea estas dos Lambdas: publican eventos y no llaman a ninguna API |

## Relacionado

- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)
- [acuerdos.md](acuerdos.md)
