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

Las filas con evento se deducen del "uso esperado" de los eventos de §6. Las demás no tienen
evento en el enunciado.

| Desde | Hacia | Evento | Servicio que valida |
|---|---|---|---|
| (nuevo) | `AVAILABLE` | `VehiclePurchased` | Disponibilidad |
| `AVAILABLE` | `RESERVED` | `VehicleReserved` | Disponibilidad |
| `RESERVED` | `AVAILABLE` | `ReservationCancelled` | Disponibilidad |
| `RESERVED` | `AVAILABLE` | `ReservationExpired` | Disponibilidad |
| `RESERVED` | `IN_USE` | `RideStarted` | Disponibilidad |
| `AVAILABLE` | `IN_USE` | `RideStarted` (inicio sin reserva, §3.1) | Disponibilidad |
| `IN_USE` | `AVAILABLE` (primer corte) | `RideFinished` ("liberación o cambio de estado del recurso") | Disponibilidad |
| PENDIENTE | `LOW_BATTERY` | `VehicleBatteryLow` | Disponibilidad |
| PENDIENTE | `WITHDRAWN` | `VehicleWithdrawnForMaintenance` | Disponibilidad |
| PENDIENTE | `AVAILABLE` | `VehicleReturnedToService` | Disponibilidad |
| `WITHDRAWN` | `CHARGING` | PENDIENTE | Disponibilidad |
| `WITHDRAWN` | `REPAIRING` | PENDIENTE | Disponibilidad |
| PENDIENTE | `READY_FOR_SERVICE` | PENDIENTE | Disponibilidad |
| PENDIENTE | `RETIRED` | PENDIENTE | Disponibilidad |

> PENDIENTE: decidir si, más allá del primer corte, un recurso pasa a otro estado tras `RideFinished` (p. ej. según la batería o la zona de destino).

Hay una propuesta concreta para las filas `PENDIENTE` de la tabla, con los eventos que las provocan, en
[propuesta-operaciones.md](../10-equipo/propuesta-operaciones.md). Falta que el grupo la confirme.

> PENDIENTE: decidir los estados de origen de `LOW_BATTERY`, `WITHDRAWN` y de la vuelta a `AVAILABLE` (¿pasa siempre por `READY_FOR_SERVICE`?).

> PENDIENTE: decidir qué eventos (nuevos o existentes) provocan `CHARGING`, `REPAIRING`, `READY_FOR_SERVICE` y `RETIRED`. Si se crean eventos nuevos, añadirlos a [03-eventos](../03-eventos/README.md).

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
