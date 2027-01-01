---
tipo: servicio
estado: borrador
responsable: Joel
---

# Disponibilidad

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | No |

## 1. Responsabilidad

Mantiene qué recursos pueden reservarse en cada momento, evitando mezclar inventario, reservas
y mantenimiento.

## 2. Qué NO hace

- No registra activos: [Inventario de recursos](inventario-de-recursos.md).
- No crea ni gestiona reservas: [Reservas](reservas.md).
- No gestiona tareas de mantenimiento: [Órdenes de mantenimiento](ordenes-de-mantenimiento.md).

## 3. Datos de los que es dueño

El conjunto de recursos reservables en cada momento, por zona.

Es dueña del **estado operativo del recurso** y valida sus transiciones
([ADR 0005](../08-adr/0005-disponibilidad-duena-del-estado-operativo.md),
[estados-recurso.md](../01-arquitectura/estados-recurso.md)).

## 4. API

Solo lectura: listar los recursos reservables por zona y tipo, y consultar un recurso. Endpoints en
[apis-de-servicios.md](apis-de-servicios.md#disponibilidad). El estado cambia solo por eventos.

Estado de la implementación: están los dos endpoints y cumplen el
[OpenAPI](../../src/contracts/api/disponibilidad.openapi.yaml). Listar exige el rol `USER`; consultar
un recurso, cualquiera de los cuatro roles, porque también lo necesita Mantenimiento para no retirar un
vehículo en uso. Si no, 403 `FORBIDDEN`. Un recurso que no existe da 404
`RESOURCE_NOT_FOUND`. El listado se ordena por `resourceId` para que la paginación sea estable.

- Paginación, correlación (`X-Correlation-Id`), logs en JSON y errores `problem+json` con `code` y
  `correlationId`, igual que en [Reservas](reservas.md#4-api).
- **Métricas:** expone `/actuator/metrics` con el `MultiGauge` Micrometer `resources_available`
  (`service=disponibilidad`, `zone=<zoneId>`), actualizado al arrancar y tras confirmar cada evento que
  cambia el estado.
- **Autenticación y CORS.** Valida el JWT de Identidad y admite el perfil local de cabeceras, igual que
  [Reservas](reservas.md#4-api).

## 5. Eventos que publica

Ninguno en la versión 1 ([contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)).

## 6. Eventos que consume

`VehiclePurchased`, `VehicleReserved`, `ReservationCancelled`, `ReservationExpired`, `RideStarted`,
`RideFinished`, `VehicleBatteryLow`, `VehicleWithdrawnForMaintenance`, `MaintenanceTaskStarted`,
`MaintenanceTaskFinished`, `VehicleReturnedToService`, `MaintenanceOrderCancelled` y `VehicleRelocated`
([catálogo](../03-eventos/README.md)). La transición que provoca cada uno está en
[estados-recurso.md](../01-arquitectura/estados-recurso.md).

Estado de la implementación:

- **Implementadas** todas esas transiciones. `RideFinished`, `VehicleReturnedToService` y
  `VehicleRelocated` cambian además la zona. Falta la baja (`RETIRED`), que no tiene evento.
- **Eventos que se ignoran.** Algunos no afectan al recurso en su estado actual, como el fin de una
  reserva cuando ya está en el taller. Cuentan como tratados, no cambian nada y se anotan en el log.
- **Idempotencia.** El `eventId` se guarda en `processed_event` en la misma transacción que el cambio
  de estado. Un evento repetido se descarta; uno que falla no deja rastro y se puede reintentar.
- **Qué hace fallar el mensaje** (y, tras tres intentos, lo lleva a la DLQ): una transición que el
  estado actual no permite, un evento de un recurso que no existe, un segundo `VehiclePurchased` del
  mismo recurso, un `schemaVersion` distinto de 1 o un sobre mal formado. Si dos eventos del mismo
  recurso llegan a la vez, la versión del recurso hace que uno falle y se reintente. Cada intento
  fallido deja un `WARN` con el `correlationId`, el tipo y el `eventId` del evento.
- **Listener de SQS** con Spring Cloud AWS (`@SqsListener`). Lee las colas de
  `urbanmove.events.sqs.queues`, una por dominio productor: reservas, viajes, adquisiciones,
  mantenimiento, detección y recolocación, con los nombres de
  [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md#nombres-del-bus). Deben existir antes de
  arrancar el servicio. Si el mensaje falla no se borra, así que vuelve a la cola y tras tres intentos
  pasa a la DLQ. Acepta el sobre en bruto (`raw_message_delivery`) o envuelto en la notificación de SNS.
- Las colas, sus DLQ y las suscripciones están en `src/infra/local/`: `bus-flujo-usuario.tf` las tres
  primeras y `bus-operaciones.tf` las otras tres.

## 7. Dependencias de otros servicios

No depende de otros servicios. Reservas la consulta antes de reservar y Viajes antes de iniciar un
viaje sin reserva, de forma síncrona
([apis-de-servicios.md](apis-de-servicios.md#llamadas-síncronas-entre-servicios)).

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

Esquema en `src/services/disponibilidad/src/main/resources/db/migration/` (Flyway). `V1` crea
`resource` (tipo, zona, estado, `version` y `updated_at`), con un índice por estado, zona y tipo, y
`processed_event` (`event_id`, tipo y momento). `V2` añade `low_battery_at` a `resource`.

## 9. Decisiones y notas

- Estructura hexagonal como Reservas, en el paquete `com.urbanmove.availability`:
  - `domain`: `Resource`, que valida las transiciones, `ResourceState`, `ResourceType` e
    identificadores. Java puro.
  - `application`: puertos de entrada `AvailabilityQueries` y `ResourceEventHandler` (con
    `ResourceEvent`), puertos de salida `ResourceRepository` y `ProcessedEvents`, y
    `AvailabilityService`, que comprueba también los permisos. Java puro.
  - `adapter.in.rest` (`AvailabilityController`), `adapter.in.sqs` (`SqsEventListener`),
    `adapter.in.events` (`EventConsumer` y `EventTranslator`, que lee el sobre e ignora los campos que
    no conoce, sin depender del transporte) y `adapter.out.persistence` (JDBC, sin JPA, con escrituras
    condicionadas a la versión).
  - `config`: conecta puertos y adaptadores y envuelve cada caso de uso en una transacción.
  - `HexagonalRulesTest` falla si `domain` o `application` importan Spring, Jakarta, Jackson, AWS o los
    adaptadores.
- Si los eventos de un recurso llegan desordenados (por ejemplo `RideStarted` antes que
  `VehicleReserved`), el que se adelanta falla y se reintenta a los 30 s; si a la tercera sigue sin
  tocarle, va a la DLQ. El orden sigue abierto en [eventos.md](../06-estandares/eventos.md). Medido el 30
  de diciembre de 2026 en LocalStack: con 20 bicis pasando por todo el taller en 0,2 s, 19 llegaron bien a
  la primera, una tardó 81 s y ninguna acabó en la DLQ.
- `low_battery_at` guarda el `occurredAt` del último `VehicleBatteryLow`. Sin él, la cancelación de una
  orden que llegaba después del siguiente aviso dejaba el recurso reservable con la orden nueva abierta.
- Caso sin resolver: si una reserva acaba cuando el recurso ya ha vuelto del taller, su mensaje va a la
  DLQ. No cambia el recurso.
- `SqsEventListenerTest` prueba el listener contra ElasticMQ, un SQS compatible que no pide token, para
  que corra también en la CI: lectura de dos colas, los dos formatos de SNS y la DLQ tras tres intentos.
  Los demás tests desactivan el listener (`urbanmove.events.sqs.enabled=false` en
  `src/test/resources/config/`).
- Para probarlo en local sin Docker Compose, `TestAvailabilityApplication` (en los tests) arranca el
  servicio con un PostgreSQL de Testcontainers. Con `SERVER_PORT=8082` queda en el puerto que espera
  Reservas. Para leer de LocalStack, `SPRING_CLOUD_AWS_SQS_ENDPOINT=http://localhost:4566` y las colas
  creadas; sin SQS, `URBANMOVE_EVENTS_SQS_ENABLED=false`.

- Participa en "cómo se evita reservar dos veces el mismo recurso" (§18).

- La doble reserva la impide la restricción única parcial de Reservas. Disponibilidad es una
  proyección con consistencia eventual y no tiene que impedirla
  ([estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md)).

## 10. Relacionado

- [reservas.md](reservas.md)
- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
