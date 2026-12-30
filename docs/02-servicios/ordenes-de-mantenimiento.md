---
tipo: servicio
estado: borrador
responsable: Oussama
---

# Órdenes de mantenimiento

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | **Sí** ("mantenimiento") |

## 1. Responsabilidad

Gestiona la retirada, recarga, reparación, revisión, asignación y reincorporación de recursos.

## 2. Qué NO hace

- No registra la avería o el reporte original: [Incidencias](incidencias.md).
- No mide la batería: [Batería y telemetría](bateria-y-telemetria.md).
- No gestiona la redistribución entre zonas: [Órdenes de recolocación](ordenes-de-recolocacion.md).

## 3. Datos de los que es dueño

Orden de mantenimiento: `resourceId`, trabajo previsto (`RECHARGE`, `REPAIR` o `INSPECTION`), motivo
(`LOW_BATTERY`, `BREAKDOWN`, `EXCESSIVE_USE` o `MANUAL`), incidencia de origen si la hay, estado, responsable, zona
de vuelta, fechas y sus tareas (tipo, quién, inicio, fin y notas).

| Estado | Significado | Siguientes |
|---|---|---|
| `OPEN` | Detectada la necesidad; el recurso sigue en la calle | `IN_PROGRESS`, `CANCELLED` |
| `IN_PROGRESS` | Recurso retirado | `COMPLETED` |
| `COMPLETED` | Recurso devuelto al servicio | Ninguno |
| `CANCELLED` | No hacía falta | Ninguno |

Un recurso tiene como mucho una orden activa (`OPEN` o `IN_PROGRESS`): lo impide un índice único parcial.

## 4. API

Todo exige rol `MAINTENANCE` o `ADMIN`. Rutas bajo `/api/v1/maintenance-orders`. Contrato:
[mantenimiento.openapi.yaml](../../src/contracts/api/mantenimiento.openapi.yaml).

| Método y ruta | Qué hace | Errores propios |
|---|---|---|
| `POST /` con `resourceId` y `type` | Abre una orden a mano. Exige `Idempotency-Key` | 409 `ACTIVE_ORDER_EXISTS`, o `IDEMPOTENCY_KEY_CONFLICT` si la clave se usó con otros datos |
| `GET /?status=&resourceId=&page=&size=` y `GET /{id}` | Consulta | 404 `MAINTENANCE_ORDER_NOT_FOUND` |
| `POST /{id}/assign` con `assigneeId` opcional | Asigna; sin él, a quien lo pide | 409 `INVALID_STATE` |
| `POST /{id}/withdraw` | Retira el recurso si está libre: `IN_PROGRESS` | 409 `INVALID_STATE` o `RESOURCE_BUSY`, 404 `RESOURCE_NOT_FOUND`, 503 `AVAILABILITY_UNREACHABLE` |
| `POST /{id}/tasks` con `type` | Empieza una recarga, reparación o revisión | 409 `TASK_IN_PROGRESS` |
| `POST /{id}/tasks/{taskId}/finish` con `notes` opcional | La termina | 404 `TASK_NOT_FOUND` |
| `POST /{id}/return` con `zoneId` | Devuelve el recurso: `COMPLETED` | 409 `NO_FINISHED_TASK`, `TASK_IN_PROGRESS` |
| `POST /{id}/cancel` | Cancela una orden `OPEN` | 409 `INVALID_STATE` |

## 5. Eventos que publica

A `urbanmove-mantenimiento-events` (`MAINTENANCE_TOPIC_ARN`), con outbox en la misma transacción que el cambio:

| Evento | Cuándo |
|---|---|
| `MaintenanceOrderCreated` | Se abre una orden; lleva `incidentId` si viene de una incidencia |
| `MaintenanceOrderCancelled` | Se cancela sin haber retirado el recurso |
| `VehicleWithdrawnForMaintenance` | Se retira el recurso; `reason` es el motivo de la orden |
| `MaintenanceTaskStarted`, `MaintenanceTaskFinished` | Empieza o termina un trabajo |
| `VehicleReturnedToService` | El recurso vuelve a la calle en `zoneId` |

Los de la orden y los de tareas no están en el catálogo del enunciado: son una
[propuesta](../10-equipo/propuesta-operaciones.md) para poder llegar a `CHARGING`, `REPAIRING` y
`READY_FOR_SERVICE`.

## 6. Eventos que consume

De `mantenimiento-deteccion-queue`, los dos que publica la
[Lambda de detección](../04-lambdas/deteccion-de-mantenimiento.md): `VehicleBatteryLow` (abre una orden de
recarga) y `MaintenanceRequired` (de reparación si es avería, de revisión si es por uso).

Un evento repetido se descarta por su `eventId`. Si el recurso ya tiene una orden activa no se abre otra: se
anota en el log. La avería no se pierde, porque su incidencia sigue abierta en [Incidencias](incidencias.md).

## 7. Dependencias de otros servicios

- **[Disponibilidad](disponibilidad.md)**, solo al retirar: `GET /api/v1/availability/{resourceId}` con el token del
  operario. Se retira en `AVAILABLE` o `LOW_BATTERY`; en otro estado, 409. Sin respuesta, 503 y la orden sigue `OPEN`:
  retirar un recurso reservado dejaría a un usuario sin él. Mismos timeouts, reintentos y circuit breaker que Reservas.
- **[Identidad](identidad.md)**: su clave pública, para validar el token. Si Identidad cae, se sigue usando la última
  que se leyó.

Lo demás (asignar, registrar tareas y devolver) funciona aunque Disponibilidad no responda.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)), con JDBC: tablas
`maintenance_order`, `maintenance_task`, `idempotency_key`, `processed_event` y `outbox`.

## 9. Decisiones y notas

- Dos personas que cambian la misma orden a la vez no se pisan: cada cambio exige la `version` que leyó
  (bloqueo optimista) y la segunda recibe 409. Se prueba con ocho retiradas simultáneas.
- Escenario de fallo (§7.1), "error al procesar una orden de mantenimiento": un mensaje que falla se reintenta
  tres veces y acaba en `mantenimiento-deteccion-dlq`. Se prueba con una cola SQS real (ElasticMQ).
- De un evento se valida solo lo que se usa: sobre, versión, recurso y motivo. Una avería no se pierde porque falte un
  campo que este servicio no lee.
- Métrica acordada `maintenance_orders_open`: órdenes en `OPEN`, contadas en la base al consultarla.
- La consulta a Disponibilidad se hace antes de abrir la transacción, para no retener una conexión mientras responde.
  No bloquea el recurso: alguien puede reservarlo justo después. Qué hacer entonces está abierto en la
  [propuesta](../10-equipo/propuesta-operaciones.md).
- Estados, API y eventos decididos por Oussama, como responsable, el 29 de diciembre de 2026. La consulta previa y
  `MaintenanceOrderCancelled` salen de la revisión de Joel de ese día.
- Diagrama de secuencia de la retirada en [flujo-mantenimiento.md](../09-flujos/flujo-mantenimiento.md).
- Depende de [#44](https://github.com/YoelRuso/UrbanMove/pull/44): sin él, Disponibilidad rechaza el token del operario
  y no se puede retirar nada.
- Falta: que Disponibilidad reaccione a estos eventos
  ([propuesta-operaciones.md](../10-equipo/propuesta-operaciones.md)) y borrar las filas publicadas del outbox.

## 10. Relacionado

- [deteccion-de-mantenimiento.md](../04-lambdas/deteccion-de-mantenimiento.md)
- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [flujo-mantenimiento.md](../09-flujos/flujo-mantenimiento.md)
