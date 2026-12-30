---
tipo: servicio
estado: borrador
responsable: Sergio
---

# Batería y telemetría

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| No | No |

## 1. Responsabilidad

Recibe o simula nivel de batería, última ubicación, kilómetros o número de usos desde la última
revisión.

## 2. Qué NO hace

- No genera órdenes de mantenimiento: lo hace la Lambda de
  [Detección de mantenimiento](../04-lambdas/deteccion-de-mantenimiento.md) o
  [Órdenes de mantenimiento](ordenes-de-mantenimiento.md).
- No registra averías reportadas: [Incidencias](incidencias.md).

## 3. Datos de los que es dueño

Nivel de batería, última ubicación, kilómetros y número de usos desde la última revisión.

Tabla `vehicle_telemetry`: `resource_id`, `battery_percent`, `current_zone_id`,
`accumulated_distance` (metros), `uses_since_last_inspection`, `last_updated`, `last_recharged_at`,
`last_inspected_at` y `version` (bloqueo optimista). Las bicicletas son eléctricas y se tratan como los
patinetes.

Reglas implementadas:

- Un recurso nuevo empieza con la batería al 100 %.
- Cada minuto de viaje, contando como entero el empezado, gasta un punto.
- La distancia se estima con la duración y una velocidad media supuesta, sin medir
  (`urbanmove.telemetry.average-speed-kmh`, 12).
- La batería baja se detecta al llegar al 20 % desde un valor mayor.
- Una revisión o reparación pone los usos a 0.
- Un viaje de un recurso desconocido lo crea con la batería al 100 % en la zona de destino.
- Como el bus no garantiza el orden: un viaje anterior a la última recarga no gasta batería, uno
  anterior a la última revisión no suma usos y solo un hecho más reciente cambia la zona. Una recarga o
  revisión que llega después de un viaje posterior a ella borra también el gasto de ese viaje.

## 4. API

Será solo de consulta: un recurso y la lista de recursos con batería baja, que pide la app de
mantenimiento (§3.2). Los casos de uso y la consulta a la base ya existen; falta la API REST.

> PENDIENTE: definir las rutas, los roles y el OpenAPI.

## 5. Eventos que publica

`VehicleBatteryLow` ("Detección de batería baja") está relacionado con este servicio.

> PENDIENTE: decidir si `VehicleBatteryLow` lo publica este servicio o la Lambda de detección de mantenimiento.

## 6. Eventos que consume

`RideFinished`, para contar usos, kilómetros y batería
([contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)).

Están los casos de uso, idempotentes por `eventId` (tabla `processed_event`), para el alta
(`VehiclePurchased`), el fin de viaje, la recarga, la revisión y la recolocación. **Todavía no hay
consumidor de colas**, así que no llega ningún evento.

> PENDIENTE: confirmar con el grupo los consumos de `VehiclePurchased` y de los eventos de
> mantenimiento y recolocación, que aún no están en el catálogo para este servicio.

## 7. Dependencias de otros servicios

> PENDIENTE: definir las dependencias.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)). Esquema en
`src/services/telemetria/src/main/resources/db/migration/` (Flyway). En local, `telemetria-db` del
`docker-compose.yml`, en el puerto 5434.

## 9. Decisiones y notas

- El flujo de mantenimiento empieza cuando "el sistema detecta un recurso con batería baja o
  avería" (§11.2).

- Se implementa como servicio propio (`src/services/telemetria`, hexagonal, puerto 8090). Hecho:
  dominio, persistencia y casos de uso. Falta: consumidor de colas, API, publicación e infraestructura.

## 10. Relacionado

- [deteccion-de-mantenimiento.md](../04-lambdas/deteccion-de-mantenimiento.md)
- [flujo-mantenimiento.md](../09-flujos/flujo-mantenimiento.md)
