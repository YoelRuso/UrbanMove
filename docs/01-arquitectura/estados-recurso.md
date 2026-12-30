---
tipo: proyecto
estado: borrador
responsable: PENDIENTE
---

# Estados del recurso

Cada recurso de movilidad tiene un ciclo de vida explícito (§5). Estos son los estados mínimos:

| Estado | Significado (§5) |
|---|---|
| `AVAILABLE` | Disponible para reserva o uso. |
| `RESERVED` | Reservado temporalmente por un usuario. |
| `IN_USE` | En uso durante un viaje. |
| `LOW_BATTERY` | Disponible solo para mantenimiento o pendiente de retirada. |
| `WITHDRAWN` | Retirado de la vía pública. |
| `CHARGING` | En proceso de recarga. |
| `REPAIRING` | En reparación. |
| `READY_FOR_SERVICE` | Listo para volver a la calle. |
| `RETIRED` | Dado de baja definitivamente. |

El grupo debe documentar **qué eventos provocan cada transición** y **qué microservicio es
responsable de validarla** (§5).

## Transiciones

Las del flujo de usuario se deducen del "uso esperado" de los eventos de §6. Las de mantenimiento,
batería y recolocación salen de [propuesta-operaciones.md](../10-equipo/propuesta-operaciones.md) y las
acepta Joel, responsable de Disponibilidad. Las valida todas Disponibilidad.

| Desde | Hacia | Evento | Servicio que valida |
|---|---|---|---|
| (nuevo) | `AVAILABLE` | `VehiclePurchased` | Disponibilidad |
| `AVAILABLE` | `RESERVED` | `VehicleReserved` | Disponibilidad |
| `RESERVED` | `AVAILABLE` | `ReservationCancelled` | Disponibilidad |
| `RESERVED` | `AVAILABLE` | `ReservationExpired` | Disponibilidad |
| `RESERVED` | `IN_USE` | `RideStarted` | Disponibilidad |
| `AVAILABLE` | `IN_USE` | `RideStarted` (inicio sin reserva, §3.1) | Disponibilidad |
| `IN_USE` | `AVAILABLE`, en la zona de destino | `RideFinished` ("liberación o cambio de estado del recurso") | Disponibilidad |
| `AVAILABLE` | `LOW_BATTERY` | `VehicleBatteryLow` | Disponibilidad |
| `LOW_BATTERY` | `AVAILABLE` | `MaintenanceOrderCancelled` | Disponibilidad |
| `AVAILABLE`, `LOW_BATTERY`, `RESERVED` | `WITHDRAWN` | `VehicleWithdrawnForMaintenance` | Disponibilidad |
| `WITHDRAWN`, `READY_FOR_SERVICE` | `CHARGING` | `MaintenanceTaskStarted` con `RECHARGE` | Disponibilidad |
| `WITHDRAWN`, `READY_FOR_SERVICE` | `REPAIRING` | `MaintenanceTaskStarted` con `REPAIR` o `INSPECTION` | Disponibilidad |
| `CHARGING`, `REPAIRING` | `READY_FOR_SERVICE` | `MaintenanceTaskFinished` | Disponibilidad |
| `READY_FOR_SERVICE` | `AVAILABLE`, en `zoneId` | `VehicleReturnedToService` | Disponibilidad |
| `AVAILABLE`, `RESERVED`, `LOW_BATTERY` | El mismo, en `toZoneId` | `VehicleRelocated` | Disponibilidad |
| PENDIENTE | `RETIRED` | PENDIENTE | Disponibilidad |

Una transición que no está en la tabla se rechaza y el mensaje se reintenta, salvo estas, que se ignoran:

- `ReservationCancelled` y `ReservationExpired` con el recurso en el taller (`WITHDRAWN`, `CHARGING`,
  `REPAIRING` o `READY_FOR_SERVICE`): lo retiraron con la reserva activa y ya no está en la calle.
- `VehicleBatteryLow` en cualquier estado que no sea `AVAILABLE` ni `IN_USE`. En `IN_USE` se reintenta,
  porque ha adelantado al `RideFinished` que lo provocó.
- `MaintenanceOrderCancelled` fuera de `LOW_BATTERY`: una orden por avería o por uso no cambia el estado
  hasta que se retira el recurso. También se ignora si ocurrió antes que el último `VehicleBatteryLow`: es
  de una orden anterior y ha llegado tarde.

> PENDIENTE: decidir qué evento provoca `RETIRED`. No lo usa ningún flujo de la demostración.

Acordado el 4 de diciembre de 2026 ([estado-y-reservas.md](estado-y-reservas.md)):

- **Dueño del estado operativo:** Disponibilidad, que lo mantiene a partir de los eventos y valida
  las transiciones ([ADR 0005](../08-adr/0005-disponibilidad-duena-del-estado-operativo.md)).
- **Doble reserva:** la impide una restricción única parcial sobre el recurso en la base de
  Reservas, aplicada solo a las reservas activas (`CREATED` y `CONFIRMED`).

> PENDIENTE: diagrama de estados (hueco).

## Estados de otras entidades

El enunciado nombra estados de otras entidades sin formalizarlos:

- Reserva: creada, confirmada, cancelada, expirada (§3.1, §4.1).
- Orden de recolocación: asignada, en curso, completada (§3.2).
- Órdenes de mantenimiento y recolocación en el dashboard: abiertas, en curso, completadas (§3.3).

Los estados de la reserva están acordados: `CREATED`, `CONFIRMED`, `CANCELLED`, `EXPIRED` y `USED`
([estado-y-reservas.md](estado-y-reservas.md)).

Los de las órdenes están en sus fichas: [mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) (`OPEN`,
`IN_PROGRESS`, `COMPLETED`, `CANCELLED`) y [recolocación](../02-servicios/ordenes-de-recolocacion.md) (los mismos
más `ASSIGNED`). Decididos por Oussama, como responsable, el 29 de diciembre de 2026.

## Relacionado

- [03-eventos/README.md](../03-eventos/README.md)
- [disponibilidad.md](../02-servicios/disponibilidad.md)
- [inventario-de-recursos.md](../02-servicios/inventario-de-recursos.md)
