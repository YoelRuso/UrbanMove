---
tipo: servicio
estado: borrador
responsable: Joel
---

# Reservas

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | **Sí** |

## 1. Responsabilidad

Crea, confirma, cancela y expira reservas. Controla que un recurso no se reserve dos veces.

## 2. Qué NO hace

- No gestiona el uso del recurso (inicio y fin): [Viajes](viajes.md).
- No decide de forma global qué recursos son reservables: [Disponibilidad](disponibilidad.md).
- No es el lugar de consulta del histórico: [Historial](historial.md).

## 3. Datos de los que es dueño

Reserva: `id`, `userId`, `resourceId`, `zoneId`, `status`, `createdAt`, `expiresAt`, `confirmedAt` y
`cancelledAt`. Estados `CREATED`, `CONFIRMED`, `CANCELLED`, `EXPIRED` y `USED`; una reserva está
activa en `CREATED` y `CONFIRMED`. Acordado el 4 de diciembre de 2026: ver
[estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md).

Una reserva `CREATED` vencida ya no se confirma ni se cancela, pero sí pasa a `USED` si llega
`RideStarted` antes de que la expiren.

## 4. API

Crear, consultar, listar, confirmar y cancelar reservas, y un endpoint interno de expiración para la
Lambda. Endpoints, roles y errores en [apis-de-servicios.md](apis-de-servicios.md#reservas).

Estado de la implementación: están todos los endpoints y cumplen el
[OpenAPI](../../src/contracts/api/reservas.openapi.yaml). `POST` responde con `Location` y la
expiración procesa como máximo 100 reservas por llamada.

- **Paginación** con `items`, `page`, `size` y `total`.
- **Correlación.** `CorrelationIdFilter` toma `X-Correlation-Id` o genera uno si falta o no es un
  UUID, lo devuelve en la respuesta, lo pone en el MDC y lo lleva a los logs (JSON, con
  `JsonLogFormatter`), a los errores, a la llamada a Disponibilidad y al sobre de los eventos.
- **Errores** `problem+json` con `code` y `correlationId`. Los errores propios de Spring (cabecera que
  falta, cuerpo inválido...) llevan como `code` el nombre del estado HTTP, por ejemplo `BAD_REQUEST`,
  porque el acuerdo no fija esos códigos.
- **`Idempotency-Key`** obligatoria al crear (400 si falta; `INVALID_IDEMPOTENCY_KEY` si está vacía o
  pasa de 200 caracteres). Se guarda por usuario: la misma clave devuelve la reserva original sin
  publicar otro evento, y usarla para otro recurso da 409 `IDEMPOTENCY_KEY_CONFLICT`. Si dos
  peticiones con la misma clave llegan a la vez, la segunda recibe ese 409 y su transacción se deshace.
- **Métricas:** expone `/actuator/metrics` con el contador Micrometer `reservations_created_total`
  (`service=reservas`), incrementado tras confirmar la transacción para no contar repeticiones
  idempotentes ni rollbacks.
- **Autenticación.** Valida el JWT de [Identidad](identidad.md) con su clave pública: firma RS256,
  emisor y caducidad ([estandares-transversales.md](../06-estandares/estandares-transversales.md#autenticación)).
  Sin token válido, 401 `UNAUTHENTICATED`. La clave se pide a `IDENTITY_JWKS_URI` con el primer token y se
  renueva cada 5 minutos; si Identidad cae, se sigue usando la última. Responde 503
  `IDENTITY_UNREACHABLE` si no tiene ninguna y no puede leerla. Está en `AuthConfig` y `RequesterResolver`, igual en
  los cuatro servicios de Joel.
- **CORS.** Admite los orígenes de `CORS_ALLOWED_ORIGINS`; por defecto, las apps en local
  (`localhost:5173` a `5175`). `/internal/**` no lo admite.
- **Perfil local.** Con `urbanmove.auth.dev-headers=true` acepta `X-User-Id` y `X-Roles` cuando no llega
  token. Por defecto está a `false`.
- Los tests validan las respuestas contra el OpenAPI y los eventos contra sus JSON Schema
  (`Contracts`, con el validador de networknt), leyendo los ficheros de `src/contracts/`.

## 5. Eventos que publica

Eventos del catálogo relacionados con esta responsabilidad: `VehicleReserved`,
`ReservationCancelled` y `ReservationExpired`.

Publica los tres por su outbox, también `ReservationExpired`. Confirmar no emite evento: no está en
el catálogo y nadie lo consume. Payloads en
[contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md).

Implementado: los tres eventos se escriben en el outbox con el sobre común y el payload completo, en la
columna `envelope`, y cumplen su JSON Schema. `source` es `reservas`.

El relay `OutboxRelay` publica en `urbanmove-reservas-events` (`urbanmove.events.sns.topic-arn`,
variable `RESERVATIONS_TOPIC_ARN`) cada segundo, en lotes de hasta 100 y en el orden en que ocurrieron:

- Envía `envelope` tal cual, con el atributo `eventType` para los filtros de suscripción.
- Marca cada fila con `published_at` al publicarla. Si SNS falla, para el lote y lo reintenta en la
  siguiente pasada: el evento no se pierde ni se adelanta otro.
- `FOR UPDATE SKIP LOCKED` evita que dos réplicas publiquen la misma fila.
- Si el proceso cae entre publicar y marcar, el evento se publica dos veces; los consumidores lo
  descartan por su `eventId`.
- Las filas publicadas no se borran todavía.

## 6. Eventos que consume

`RideStarted`, que pasa la reserva a `USED` cuando el viaje se inicia con reserva.

Implementado en `RideEventListener`, que lee `reservas-viajes-queue`. Está apagado por defecto y se
activa con `RIDE_EVENTS_ENABLED=true`.

- Los viajes sin reserva y los demás eventos del tópico se ignoran.
- Los repetidos se descartan por `eventId` (tabla `processed_event`, en la misma transacción).
- Falla, y tras tres intentos va a la DLQ, si la versión no es la 1, si la reserva no existe, si es de
  otro recurso o si ya no está activa (por ejemplo, expirada antes de que llegue el evento).

La cola, su DLQ y la suscripción están en `src/infra/local/bus-flujo-usuario.tf`. Probado el 8 de
diciembre de 2026 dentro del [flujo de usuario](../07-devops/probar-flujo-usuario-en-local.md).

## 7. Dependencias de otros servicios

Al crear, consulta `GET /api/v1/availability/{resourceId}` de [Disponibilidad](disponibilidad.md).
Timeouts de 1 s de conexión y 2 s de lectura, 2 reintentos (es un GET) y circuit breaker. Si
Disponibilidad no responde, falla cerrado: 503 `AVAILABILITY_UNREACHABLE` y no se reserva
([estandares-transversales.md](../06-estandares/estandares-transversales.md)).

Estado de la implementación: `AvailabilityClient` (`urbanmove.availability.*`, URL en
`AVAILABILITY_BASE_URL`). 404 (sin reintentar) o `reservable: false` dan 409; timeout, error de red
o 5xx ejecutan hasta 2 reintentos con espera creciente (100 ms y 200 ms) y, si fallan o responden otro
error, dan 503 y no se reserva. `AvailabilityCircuitBreaker` abre al fallar el 50 % de 10 llamadas y
espera 10 s antes de probar una única petición en semiabierto; mientras está abierto, falla cerrado
con 503 sin llamar a Disponibilidad. Reenvía `X-Correlation-Id` y la identidad de la petición
(`Authorization` y, en el perfil local, `X-User-Id` y `X-Roles`): sin ella Disponibilidad responde
401. Reservas ya no llama a Disponibilidad para liberar el recurso: Disponibilidad se entera por los
eventos.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

Esquema provisional en `src/services/reservas/src/main/resources/db/migration/` (Flyway): tabla
`reservation`, tabla `processed_event` (`V5`) y tabla `outbox`, que se escribe en la misma transacción que la reserva. `V2` añade
`zone_id`, `confirmed_at` y `cancelled_at`, y el índice único parcial `reservation_active_resource`
(una reserva activa por recurso). `V3` pasa `zone_id` a UUID y añade al outbox `correlation_id`,
`schema_version` y `envelope` (JSONB). `V4` crea `idempotency_key` (usuario, clave y reserva). Una
base local con filas anteriores hay que recrearla con `docker compose down -v`.

## 9. Decisiones y notas

- El código va en inglés y la documentación en español
  ([idioma-del-codigo.md](../06-estandares/idioma-del-codigo.md)).
- Estructura hexagonal según la Opción 1 y el diagrama
  [reservas-por-dentro.html](../01-arquitectura/diagramas/reservas-por-dentro.html), en el paquete
  `com.urbanmove.reservations` (el diagrama aún usa los nombres en español):
  - `domain`: agregado `Reservation`, `ReservationStatus`, `ReservationEvent` e identificadores. Java puro.
  - `application`: puerto de entrada `ReservationUseCases` (con `Requester` y `Role`), puertos de
    salida `ReservationRepository`, `ResourceGateway`, `EventPublisher` e `IdempotencyKeys`, y
    `ReservationService`, que
    comprueba también los permisos. Java puro.
  - `adapter.out.persistence` (JPA, con escrituras condicionales, e `IdempotencyKeyJdbcAdapter`),
    `adapter.out.outbox` (`EventEnvelope`, el outbox y `OutboxRelay`, que lo publica con `SnsBusPublisher`),
    `adapter.out.http` (`AvailabilityClient`), `adapter.in.rest` (`ReservationController`,
    `RequesterResolver`, `CorrelationIdFilter` y `RestExceptionHandler`) y
    `adapter.in.sqs` (`RideEventListener`).
  - `config`: conecta puertos y adaptadores, envuelve cada caso de uso en una transacción y tiene
    `CorrelationId` y el formato JSON de los logs.
  - El test `HexagonalRulesTest` falla si `domain` o `application` importan Spring, JPA, AWS o
    los adaptadores.
- Doble reserva: el `INSERT ... ON CONFLICT DO NOTHING` contra el índice único parcial impide dos
  reservas activas del mismo recurso, aunque lleguen a la vez a réplicas distintas. Los cambios de
  estado son `UPDATE ... WHERE status = <esperado>`: si confirmar y expirar compiten, solo gana uno y el
  otro recibe 409 `INVALID_STATE`.
- La llamada a Disponibilidad ocurre dentro de la transacción de creación, así que ocupa una conexión
  a la base mientras espera (2 s como máximo). Si se nota con carga, se saca de la transacción.
- Debe poder escalar horizontalmente (§7.2).
- Candidato a vista de componentes en el PDF (§4.2) y a diagrama de secuencia de reserva.
- La expiración la dispara cada minuto la Lambda
  [Expiración de reservas](../04-lambdas/expiracion-de-reservas.md), que llama al endpoint interno.
- Preguntas de defensa: cómo se evita la doble reserva y qué ocurre cuando una reserva caduca
  (§18).

- Doble reserva: restricción única parcial sobre el recurso, solo para reservas activas. Expiración a
  los 15 minutos de crearse, configurable. Acordado el 4 de diciembre de 2026
  ([estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md)).

## 10. Relacionado

- [disponibilidad.md](disponibilidad.md)
- [viajes.md](viajes.md)
- [expiracion-de-reservas.md](../04-lambdas/expiracion-de-reservas.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
- [probar-reservas-en-local.md](../07-devops/probar-reservas-en-local.md)
