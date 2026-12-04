---
tipo: proyecto
estado: revisado
responsable: Joel
---

# Estado del recurso y estados de la reserva

Acordado por el grupo (registrado el 4 de diciembre de 2026). Afecta a servicios de Joel, pero
Oussama y Sergio producen eventos que cambian el estado. El dueño del estado operativo está además en
el [ADR 0005](../08-adr/0005-disponibilidad-duena-del-estado-operativo.md). El índice de decisiones
está en [contratos-compartidos.md](../10-equipo/contratos-compartidos.md).

## Dueño del estado operativo del recurso

El enunciado reparte la información entre Inventario, Disponibilidad y Mantenimiento sin decir quién
manda. Se elige la opción B.

| Opción | A favor | En contra |
|---|---|---|
| A. Inventario dueño de todo el estado | Una sola fuente | Inventario se vuelve camino caliente de reservas y viajes, y mezcla estado administrativo y operativo |
| **B. Disponibilidad dueña del estado operativo; Inventario, del activo y su estado administrativo** | Separa lo que el enunciado separa. Disponibilidad ya decide qué es reservable | Disponibilidad depende de recibir bien los eventos |
| C. Sin dueño único, estado derivado | Cada servicio manda sobre lo suyo | Es lo más difícil de explicar en la defensa |

Con la opción B, Disponibilidad mantiene el estado a partir de los eventos y valida las transiciones.

## Transiciones del primer corte

Solo las del flujo de usuario ([flujo-usuario.md](../09-flujos/flujo-usuario.md)).

| Evento | Desde | Hacia |
|---|---|---|
| `VehiclePurchased` | (nuevo) | `AVAILABLE` |
| `VehicleReserved` | `AVAILABLE` | `RESERVED` |
| `ReservationCancelled` | `RESERVED` | `AVAILABLE` |
| `ReservationExpired` | `RESERVED` | `AVAILABLE` |
| `RideStarted` | `RESERVED` o `AVAILABLE` | `IN_USE` |
| `RideFinished` | `IN_USE` | `AVAILABLE` |

Las transiciones de mantenimiento (`CHARGING`, `REPAIRING`, `READY_FOR_SERVICE`, `RETIRED`) y las de
batería baja siguen abiertas en [estados-recurso.md](estados-recurso.md) hasta que se implementen
sus servicios.

## Mecanismo contra la doble reserva

Se usa una restricción única parcial en PostgreSQL sobre el recurso, aplicada solo a las
reservas activas. Es independiente de quién sea dueño del estado y se explica en una frase en la
defensa (§18).

| Opción | A favor | En contra |
|---|---|---|
| **Restricción única parcial en la base de Reservas** | Simple y robusta. La base rechaza la segunda reserva | Solo protege dentro de Reservas |
| Bloqueo optimista con versión | Funciona sin restricción en la base | Exige reintentos y más código |
| Bloqueo desde Disponibilidad | Protección global | Añade acoplamiento síncrono entre Reservas y Disponibilidad |

Disponibilidad queda como proyección con consistencia eventual y no tiene que impedir el doble
reservado.

## Estados de la reserva

Se añade `USED` a los cuatro que cita el enunciado (§3.1, §4.1), para que una reserva deje de
estar activa cuando empieza el viaje. Reservas consume `RideStarted` y pasa la reserva a `USED`.

| Estado | Significado | Siguientes estados |
|---|---|---|
| `CREATED` | Reserva creada. Retiene el recurso hasta `expiresAt` | `CONFIRMED`, `CANCELLED`, `EXPIRED`, `USED` |
| `CONFIRMED` | Confirmada por el usuario | `CANCELLED`, `USED` |
| `CANCELLED` | Cancelada por el usuario | Ninguno |
| `EXPIRED` | No se confirmó a tiempo | Ninguno |
| `USED` | Ha empezado el viaje | Ninguno |

Una reserva está activa en `CREATED` y `CONFIRMED`, y la restricción única parcial se aplica solo a
esas. Expira a los 15 minutos de crearse, que es el valor que ya usa el spike y que se puede
configurar. Solo expiran las reservas en `CREATED`. Confirmar no emite evento, porque el catálogo no
lo tiene y nadie lo consume.

## Expiración

La Lambda de [expiración de reservas](../04-lambdas/expiracion-de-reservas.md) se programa cada minuto
con EventBridge Scheduler y llama a un endpoint interno de Reservas que expira las reservas vencidas.
`ReservationExpired` lo publica Reservas, no la Lambda: ningún servicio escribe en los datos de otro y
Reservas ya tiene el outbox. El coste es que una reserva puede tardar hasta un minuto en liberarse
después de vencer. Con esto queda cerrado el disparador que el
[ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md) dejaba abierto.

## Relacionado

- [contratos-compartidos.md](../10-equipo/contratos-compartidos.md)
- [estados-recurso.md](estados-recurso.md)
- [reservas.md](../02-servicios/reservas.md)
