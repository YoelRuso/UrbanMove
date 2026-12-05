---
tipo: servicio
estado: borrador
responsable: Joel
---

# Inventario de recursos

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | No |

## 1. Responsabilidad

Registra bicicletas y patinetes como activos: identificador, tipo, fecha de compra, modelo y
estado administrativo.

## 2. Qué NO hace

- No decide qué recursos pueden reservarse: eso es de [Disponibilidad](disponibilidad.md),
  que existe precisamente para "evitar mezclar inventario, reservas y mantenimiento".
- No registra la compra: [Adquisiciones](adquisiciones.md) la registra y publica eventos
  para inventario.
- No gestiona telemetría: eso es de [Batería y telemetría](bateria-y-telemetria.md).

## 3. Datos de los que es dueño

Activo: identificador, tipo (bicicleta o patinete), fecha de compra, modelo y estado
administrativo.

El estado administrativo vale `ACTIVE` en la versión 1 y es independiente del estado operativo, que
es de [Disponibilidad](disponibilidad.md)
([ADR 0005](../08-adr/0005-disponibilidad-duena-del-estado-operativo.md)).

## 4. API

Solo consulta de activos, para `MAINTENANCE` y `ADMIN`: el alta llega por `VehiclePurchased`, así que
no hay `POST`. Endpoints en [apis-de-servicios.md](apis-de-servicios.md#inventario).

Estado de la implementación: están los dos endpoints y cumplen el
[OpenAPI](../../src/contracts/api/inventario.openapi.yaml). Los dos exigen `MAINTENANCE` o `ADMIN`; si
no, 403 `FORBIDDEN`. Un activo que no existe da 404 `ASSET_NOT_FOUND`. El listado filtra por `type` y
`status` (los dos opcionales) y se ordena por fecha de compra, de la más reciente a la más antigua, con
el `resourceId` como desempate para que la paginación sea estable.

- Paginación, correlación (`X-Correlation-Id`), logs en JSON y errores `problem+json` con `code` y
  `correlationId`, igual que en [Reservas](reservas.md#4-api).
- **Autenticación.** Falta: no valida el JWT. Usa el mismo perfil local de cabeceras que Reservas
  (`urbanmove.auth.dev-headers`, `X-User-Id` y `X-Roles`); por defecto todo responde 401.

## 5. Eventos que publica

Ninguno en la versión 1 ([contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)).

> PENDIENTE: decidir si publica un evento al dar de baja un recurso (`RETIRED`).

## 6. Eventos que consume

| Evento | Para qué |
|---|---|
| `VehiclePurchased` | Incorporar un recurso nuevo. Adquisiciones "publica eventos para inventario" (§4.1). |

Estado de la implementación:

- **Alta.** Guarda `resourceId`, `resourceType`, `model` y `purchasedAt` del evento, con el estado
  `ACTIVE`. No guarda `initialZoneId`: la zona es de [Disponibilidad](disponibilidad.md).
- **Idempotencia.** El `eventId` se guarda en `processed_event` en la misma transacción que el alta.
  Un evento repetido se descarta; uno que falla no deja rastro y se puede reintentar.
- **Qué hace fallar el mensaje** (y, tras tres intentos, lo lleva a la DLQ): un segundo
  `VehiclePurchased` del mismo recurso con otro `eventId`, un `schemaVersion` distinto de 1 o un sobre
  o un `payload` que no cumplen el contrato (tipo desconocido, `model` vacío, fecha o UUID mal
  formados). Cada intento fallido deja un `WARN` con el `correlationId`, el tipo y el `eventId`.
- Cualquier otro tipo de evento se ignora sin error y se anota en el log.
- **Listener de SQS** con Spring Cloud AWS (`@SqsListener`). Lee `inventario-adquisiciones-queue`, según
  la convención de [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md#nombres-del-bus), y
  acepta los mensajes de SNS en bruto o envueltos en una notificación.
- **Terraform.** El tópico `urbanmove-adquisiciones-events`, la cola, su DLQ (`maxReceiveCount = 3`) y
  la suscripción en bruto están en `src/infra/local/bus-adquisiciones.tf`, con el módulo reutilizable
  `src/infra/modules/consumer-queue`. El tiempo de visibilidad es el de SQS por defecto (30 s) mientras
  siga abierto en [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md#nombres-del-bus).
- **Probado a mano** contra LocalStack: [probar-inventario-en-local.md](../07-devops/probar-inventario-en-local.md).

## 7. Dependencias de otros servicios

Ninguna síncrona: solo recibe `VehiclePurchased` por el bus.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

Esquema en `src/services/inventario/src/main/resources/db/migration/` (Flyway). `V1` crea `asset`
(tipo, modelo, fecha de compra, estado administrativo y `registered_at`, el momento del alta), con un
índice por tipo, estado y fecha de compra, y `processed_event` (`event_id`, tipo y momento).

## 9. Decisiones y notas

> PENDIENTE: decidir si Inventario es el dueño del estado `RETIRED` (baja definitiva).

- Estructura hexagonal como Disponibilidad, en el paquete `com.urbanmove.inventory`:
  - `domain`: `Asset`, `AdministrativeStatus`, `ResourceType` y `ResourceId`. Java puro.
  - `application`: puertos de entrada `AssetQueries` y `PurchaseHandler` (con `VehiclePurchased`),
    puertos de salida `AssetRepository` y `ProcessedEvents`, e `InventoryService`, que comprueba
    también los permisos. Java puro.
  - `adapter.in.rest` (`AssetController`), `adapter.in.sqs` (`SqsEventListener`), `adapter.in.events`
    (`EventConsumer` y `EventTranslator`, sin depender del transporte) y `adapter.out.persistence`
    (JDBC, sin JPA).
  - `config`: conecta puertos y adaptadores y envuelve cada caso de uso en una transacción.
  - `HexagonalRulesTest` falla si `domain` o `application` importan Spring, Jakarta, Jackson, AWS o los
    adaptadores.
- `model` se guarda como `TEXT`: el contrato no fija una longitud máxima.
- `SqsEventListenerTest` prueba el listener contra ElasticMQ, que corre también en la CI: los dos
  formatos de SNS y la DLQ tras tres intentos. Los demás tests desactivan el listener.
- Para probarlo en local sin Docker Compose, `TestInventoryApplication` (en los tests) arranca el
  servicio con un PostgreSQL de Testcontainers. Nadie lo llama, así que el puerto da igual; para no
  chocar con los demás servicios en local, `SERVER_PORT=8085`. Para leer de LocalStack,
  `SPRING_CLOUD_AWS_SQS_ENDPOINT=http://localhost:4566` y la cola creada; sin SQS,
  `URBANMOVE_EVENTS_SQS_ENABLED=false`.

## 10. Relacionado

- [adquisiciones.md](adquisiciones.md)
- [disponibilidad.md](disponibilidad.md)
- [propiedad-de-datos.md](../01-arquitectura/propiedad-de-datos.md)
