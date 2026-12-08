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

## Implementación

Código y pruebas en `src/lambdas/expiracion-reservas/`, solo con la biblioteca estándar. Terraform la
empaqueta y la programa en `src/infra/local/lambda-expiracion.tf` (LocalStack).

| Variable de entorno | Para qué |
|---|---|
| `RESERVATIONS_BASE_URL` | URL de Reservas. En local, `http://host.docker.internal:8081` |
| `DEV_AUTH_HEADERS` | Con `true` envía `X-User-Id` y `X-Roles: SYSTEM`. Si no, falla sin llamar |

La identidad por cabeceras es **provisional y solo local**, como en Reservas: en AWS no funcionará
hasta decidir el token, y entonces solo cambia `auth_headers()`.

Cada ejecución genera un `X-Correlation-Id`, lo envía a Reservas y lo escribe en un log JSON con el
número de reservas expiradas.

Comprobado en LocalStack el 8 de diciembre de 2026: el Scheduler la invoca cada minuto con
`python3.14` y una reserva vencida pasa a `EXPIRED`. En AWS no se ha probado.

Para repetirlo: arrancar LocalStack (`docker compose up -d localstack`), Reservas como en
[probar-reservas-en-local.md](../07-devops/probar-reservas-en-local.md) (con validez de 20 s y `--server.port=8081`) y
`terraform apply` en `src/infra/local`. Después, crear una reserva y esperar hasta un minuto y medio.

## Parámetros

Una reserva expira a los 15 minutos de crearse, valor configurable en Reservas. Puede tardar hasta un
minuto más en liberarse.

## Idempotencia y errores

Solo expiran las reservas en `CREATED`. Reservas cambia el estado con una actualización condicional
(`WHERE status = 'CREATED'`), así que una reserva confirmada o usada al mismo tiempo no se expira. Si
la llamada falla, la siguiente ejecución, un minuto después, expira lo pendiente: la Lambda marca la
invocación como errónea y ni ella ni el Scheduler reintentan.

Reservas expira como máximo 100 por llamada y la Lambda llama una vez, así que el resto espera al
minuto siguiente.

## Notas

- Pregunta de defensa: "¿Qué ocurre cuando una reserva caduca?" (§18).

## Relacionado

- [reservas.md](../02-servicios/reservas.md)
- [disponibilidad.md](../02-servicios/disponibilidad.md)
- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
