---
tipo: servicio
estado: revisado
responsable: Joel
---

# APIs de los servicios

Acordado por el grupo (registrado el 4 de diciembre de 2026). Cada ficha enlaza aquí desde su
sección "API". Cubre los
servicios de Joel (Reservas, Viajes, Disponibilidad, Inventario y Zonas) y el mínimo de Identidad del
que dependen todos. Sigue las convenciones de
[estandares-transversales.md](../06-estandares/estandares-transversales.md).
Cada tabla tiene su OpenAPI en [src/contracts/api/](../../src/contracts/api/); si no coinciden, se
corrigen los dos en el mismo cambio.

Roles: `USER`, `MAINTENANCE`, `ADMIN` y `SYSTEM` (llamadas internas, como la de la Lambda de expiración).

Todo endpoint que exige token responde 401 `UNAUTHENTICATED` si falta o no es válido, y 503
`IDENTITY_UNREACHABLE` si el servicio no puede leer la clave pública con la que comprobarlo.

## Identidad

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `POST /api/v1/auth/register` | Público | 201 con `userId`. Crea siempre el rol `USER` |
| `POST /api/v1/auth/login` | Público | 200 con `accessToken`, `tokenType` (`Bearer`) y `expiresIn` |
| `GET /api/v1/auth/me` | Autenticado | 200 con `userId`, `email` y `roles` de la propia cuenta |
| `GET /.well-known/jwks.json` | Público | 200 con las claves públicas para validar el token |
| `PUT /api/v1/users/{userId}/roles` | `ADMIN` | 204. Así se asignan `MAINTENANCE` y `ADMIN` |

## Disponibilidad

No tiene escrituras: el estado del recurso cambia solo por eventos.

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `GET /api/v1/availability?zoneId=&type=&page=&size=` | `USER` | 200 con una página de `resourceId`, `type` y `zoneId` de los recursos reservables |
| `GET /api/v1/availability/{resourceId}` | `USER`, `MAINTENANCE`, `ADMIN`, `SYSTEM` | 200 con `resourceId`, `reservable`, `state` y `zoneId`. 404 si no existe |

## Inventario

El alta llega solo por el evento `VehiclePurchased`, así que no hay `POST`. El estado administrativo
toma el valor `ACTIVE` en la versión 1.

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `GET /api/v1/assets/{resourceId}` | `MAINTENANCE`, `ADMIN` | 200 con `resourceId`, `type`, `model`, `purchasedAt` y `administrativeStatus`. 404 si no existe |
| `GET /api/v1/assets?type=&status=&page=&size=` | `MAINTENANCE`, `ADMIN` | 200 con una página de activos |

## Zonas

Servicio opcional. Se puede empezar con datos semilla y la misma API.

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `GET /api/v1/zones?page=&size=` | Cualquier usuario autenticado | 200 con una página de `id` y `name` |
| `GET /api/v1/zones/{zoneId}` | Cualquier usuario autenticado | 200 con `id`, `name` y `parkingAllowed`. 404 si no existe |

## Reservas

La reserva se representa con `id`, `userId`, `resourceId`, `zoneId`, `status`, `createdAt`,
`expiresAt`, `confirmedAt` y `cancelledAt`. El `userId` sale siempre del token, nunca del cuerpo.

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `POST /api/v1/reservations` con `resourceId` | `USER` | 201 con la reserva. Exige `Idempotency-Key`. 409 `RESOURCE_UNAVAILABLE` si no es reservable o ya está reservado. 503 `AVAILABILITY_UNREACHABLE` si Disponibilidad no responde |
| `GET /api/v1/reservations/{id}` | `USER` dueño, `ADMIN`, `SYSTEM` | 200. 403 si es de otro usuario. 404 si no existe |
| `GET /api/v1/reservations?status=&page=&size=` | `USER` (solo las suyas), `ADMIN` | 200 con una página |
| `POST /api/v1/reservations/{id}/confirm` | `USER` dueño | 200. 409 `INVALID_STATE` si no está en `CREATED` o ya venció |
| `POST /api/v1/reservations/{id}/cancel` | `USER` dueño | 200. 409 `INVALID_STATE` si ya terminó |
| `POST /internal/v1/reservations/expire` | `SYSTEM` | 200 con `expired`, el número de reservas expiradas |

Al crear, Reservas pregunta a Disponibilidad, inserta la reserva (la restricción única impide el doble
reservado) y guarda `VehicleReserved` en el outbox, todo en una transacción. Los cambios de estado son
actualizaciones condicionales (`WHERE status = 'CREATED'`), de modo que confirmar y expirar a la vez
no se pisan. Los estados están en
[estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md).

## Viajes

El viaje se representa con `id`, `userId`, `resourceId`, `reservationId`, `status` (`IN_PROGRESS` o
`FINISHED`), `originZoneId`, `destinationZoneId`, `startedAt`, `finishedAt`, `durationSeconds` y
`preliminaryCost` (`amount` y `currency`).

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `POST /api/v1/rides` con `resourceId` y `reservationId` opcional | `USER` | 201 con el viaje. Exige `Idempotency-Key`. 403 si la reserva es de otro usuario. 404 si no existe. 409 `RESERVATION_NOT_ACTIVE` o `RESOURCE_UNAVAILABLE` |
| `POST /api/v1/rides/{id}/finish` con `destinationZoneId` | `USER` dueño | 200 con el viaje terminado. 400 `ZONE_NOT_ALLOWED`. 409 `INVALID_STATE`. 503 `ZONES_UNREACHABLE` |
| `GET /api/v1/rides/{id}` | `USER` dueño, `ADMIN` | 200. 403 si es de otro usuario. 404 si no existe |
| `GET /api/v1/rides?status=&page=&size=` | `USER` (solo los suyos), `ADMIN` | 200 con una página |

## Servicios de operaciones

Los diseña su responsable y no los llama ningún otro servicio, solo la app de mantenimiento. Repetir una
`Idempotency-Key` con otros datos da 409 `IDEMPOTENCY_KEY_CONFLICT` en todos. Endpoints en sus fichas: [Adquisiciones](adquisiciones.md), [Mantenimiento](ordenes-de-mantenimiento.md),
[Recolocación](ordenes-de-recolocacion.md) e [Incidencias](incidencias.md).

## Llamadas síncronas entre servicios

| Desde | Hacia | Para qué | Si falla |
|---|---|---|---|
| Reservas | `GET /api/v1/availability/{resourceId}` | Comprobar que el recurso es reservable | 503 `AVAILABILITY_UNREACHABLE`. No se reserva |
| Viajes | `GET /api/v1/reservations/{id}` | Validar dueño y estado al iniciar con reserva | 503 y el usuario reintenta |
| Viajes | `GET /api/v1/availability/{resourceId}` | Iniciar sin reserva | 503 y el usuario reintenta |
| Viajes | `GET /api/v1/zones/{zoneId}` | Validar la zona de destino al finalizar | 503 `ZONES_UNREACHABLE` y el usuario reintenta |
| Mantenimiento | `GET /api/v1/availability/{resourceId}` | Comprobar que el recurso está libre antes de retirarlo ([propuesta](../10-equipo/propuesta-operaciones.md)) | 503 `AVAILABILITY_UNREACHABLE`. No se retira |
| Lambda de expiración | `POST /internal/v1/reservations/expire` | Expirar las reservas vencidas, cada minuto | Reintenta en el minuto siguiente |

Todas las llamadas propagan `Authorization` y `X-Correlation-Id`.

## Abierto

No lo cubre el acuerdo y sigue por decidir:

- Cómo obtiene la Lambda su token con rol `SYSTEM`. Opciones: un cliente de servicio en Identidad o
  una clave guardada en Secrets Manager.
- Si Zonas se implementa o se resuelve con datos semilla.

## Relacionado

- [contratos-compartidos.md](../10-equipo/contratos-compartidos.md)
- [README.md](README.md)
