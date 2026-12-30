---
tipo: servicio
estado: borrador
responsable: Oussama
---

# Órdenes de recolocación

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | No |

## 1. Responsabilidad

Gestiona la redistribución de recursos entre zonas a partir de reglas o indicadores de demanda.

## 2. Qué NO hace

- No calcula los data marts de demanda: los construye la capa analítica
  ([data-marts.md](../05-datos/data-marts.md)).
- No gestiona reparaciones ni recargas: [Órdenes de mantenimiento](ordenes-de-mantenimiento.md).

## 3. Datos de los que es dueño

Orden de recolocación: zona de origen (con exceso), zona de destino (con déficit), tipo de recurso, cantidad
prevista (de 1 a 50), estado, origen (`MANUAL` o `DEMAND`), responsable, fechas y, al completarla, qué
recursos se movieron.

| Estado | Significado | Siguientes |
|---|---|---|
| `OPEN` | Creada y sin responsable | `ASSIGNED`, `CANCELLED` |
| `ASSIGNED` | Con responsable; se puede cambiar | `ASSIGNED`, `IN_PROGRESS`, `CANCELLED` |
| `IN_PROGRESS` | Moviendo los recursos | `COMPLETED` |
| `COMPLETED`, `CANCELLED` | Terminada | Ninguno |

Solo puede haber una orden activa por zona de destino y tipo de recurso: lo impide un índice único parcial.

## 4. API

Todo exige rol `MAINTENANCE` o `ADMIN`. Rutas bajo `/api/v1/relocation-orders`. Contrato:
[recolocacion.openapi.yaml](../../src/contracts/api/recolocacion.openapi.yaml).

| Método y ruta | Qué hace | Errores propios |
|---|---|---|
| `POST /` con zonas, tipo y cantidad | Crea una orden a mano. Exige `Idempotency-Key` | 409 `ACTIVE_ORDER_EXISTS`, o `IDEMPOTENCY_KEY_CONFLICT` si la clave se usó con otros datos; 400 `SAME_ZONE` |
| `GET /?status=&toZoneId=&page=&size=` y `GET /{id}` | Consulta | 404 `RELOCATION_ORDER_NOT_FOUND` |
| `POST /{id}/assign` con `assigneeId` opcional | Asigna; sin él, a quien lo pide | 409 `INVALID_STATE` |
| `POST /{id}/start` | Empieza el traslado | 409 `INVALID_STATE` |
| `POST /{id}/complete` con `resourceIds` | La completa con lo que se movió de verdad | 400 `INVALID_MOVED_RESOURCES` |
| `POST /{id}/cancel` | Cancela una orden sin empezar | 409 `INVALID_STATE` |

## 5. Eventos que publica

A `urbanmove-recolocacion-events` (`RELOCATION_TOPIC_ARN`), con outbox en la misma transacción que el cambio:

- `RelocationOrderCreated`: al crear la orden, a mano o por demanda.
- `RelocationOrderCompleted`: al completarla, con la cantidad movida, que puede ser menor que la prevista.
- `VehicleRelocated`: uno por recurso movido, para que Disponibilidad cambie su zona. No está en el catálogo del
  enunciado: es una [propuesta](../10-equipo/propuesta-operaciones.md).

Asignar, empezar y cancelar no emiten evento: ningún otro servicio lo necesita.

## 6. Eventos que consume

`DemandHotspotDetected`, de `recolocacion-demanda-queue`, que publica la
[Lambda de recolocación](../04-lambdas/recolocacion.md). Con zona de origen, tipo y cantidad sugeridos crea la
orden. No la crea, y lo anota en el log, si el aviso no trae propuesta, si ya hay una orden activa para esa
zona y tipo o si el evento está repetido (`eventId`).

## 7. Dependencias de otros servicios

Ninguna llamada a otros servicios, salvo leer la clave pública de [Identidad](identidad.md); si cae, se sigue
usando la última leída. No comprueba que
las zonas o los recursos existan: la propuesta sale del data mart y quien completa la orden tiene los recursos
delante.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)), con JDBC: tablas
`relocation_order`, `relocated_resource`, `idempotency_key`, `processed_event` y `outbox`.

## 9. Decisiones y notas

- Mínimo para aprobar: "Generación de órdenes de recolocación a partir de datos de demanda" (§14).
- La regla de §8.3 la evalúa la [Lambda](../04-lambdas/recolocacion.md), no este servicio: así se cambian los
  umbrales sin tocar las órdenes.
- Dos personas que cambian la misma orden a la vez no se pisan: el `UPDATE` exige el estado y el responsable
  que se leyeron, y la segunda recibe 409.
- Métrica `relocation_orders_completed_total`, contada tras confirmar la transacción.
- Estados, API y eventos decididos por Oussama, como responsable, el 29 de diciembre de 2026.
- Diagrama de secuencia (§4.2) en
  [flujo-analitica-y-recolocacion.md](../09-flujos/flujo-analitica-y-recolocacion.md).
- Falta: que Disponibilidad consuma `VehicleRelocated`. Hasta entonces, un recurso movido sigue en su zona
  antigua en la búsqueda ([propuesta-operaciones.md](../10-equipo/propuesta-operaciones.md)).

## 10. Relacionado

- [recolocacion.md](../04-lambdas/recolocacion.md)
- [data-marts.md](../05-datos/data-marts.md)
- [flujo-analitica-y-recolocacion.md](../09-flujos/flujo-analitica-y-recolocacion.md)
