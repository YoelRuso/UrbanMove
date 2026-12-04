---
tipo: lambda
estado: borrador
responsable: Joel
---

# Lambda: Expiración de reservas

**Obligatoria:** PENDIENTE (ver [README](README.md)).

## Qué hace (§4.3)

Libera un recurso si una reserva no se confirma en el tiempo establecido.

Acordado el 4 de diciembre de 2026: ver
[estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md).

## Disparador

Programado cada minuto con EventBridge Scheduler.

## Entrada

Ninguna: la Lambda no lee eventos ni datos de Reservas.

## Salida y efectos

Llama a `POST /internal/v1/reservations/expire` de [Reservas](../02-servicios/reservas.md) con un
token de rol `SYSTEM`. Reservas expira las reservas vencidas y publica `ReservationExpired` por su
outbox; la Lambda no publica eventos ni escribe en datos de otro servicio.

> PENDIENTE: decidir cómo obtiene la Lambda su token `SYSTEM` (cliente de servicio en Identidad o clave en Secrets Manager).

## Parámetros

Una reserva expira a los 15 minutos de crearse, valor configurable en Reservas. Puede tardar hasta un
minuto más en liberarse.

## Idempotencia y errores

Solo expiran las reservas en `CREATED`. Reservas cambia el estado con una actualización condicional
(`WHERE status = 'CREATED'`), así que una reserva confirmada o usada al mismo tiempo no se expira. Si
la llamada falla, la siguiente ejecución, un minuto después, expira lo pendiente.

## Notas

- Pregunta de defensa: "¿Qué ocurre cuando una reserva caduca?" (§18).

## Relacionado

- [reservas.md](../02-servicios/reservas.md)
- [disponibilidad.md](../02-servicios/disponibilidad.md)
- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
