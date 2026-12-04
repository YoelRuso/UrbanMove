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

## 5. Eventos que publica

Ninguno en la versión 1 ([contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)).

## 6. Eventos que consume

`VehiclePurchased`, `VehicleReserved`, `ReservationCancelled`, `ReservationExpired`, `RideStarted`,
`RideFinished`, `VehicleBatteryLow`, `VehicleWithdrawnForMaintenance` y `VehicleReturnedToService`
([catálogo](../03-eventos/README.md)). La transición que provoca cada uno está en
[estados-recurso.md](../01-arquitectura/estados-recurso.md); las de mantenimiento y batería siguen
abiertas allí.

## 7. Dependencias de otros servicios

No depende de otros servicios. Reservas la consulta antes de reservar y Viajes antes de iniciar un
viaje sin reserva, de forma síncrona
([apis-de-servicios.md](apis-de-servicios.md#llamadas-síncronas-entre-servicios)).

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

## 9. Decisiones y notas

- Participa en "cómo se evita reservar dos veces el mismo recurso" (§18).

- La doble reserva la impide la restricción única parcial de Reservas. Disponibilidad es una
  proyección con consistencia eventual y no tiene que impedirla
  ([estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md)).

## 10. Relacionado

- [reservas.md](reservas.md)
- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
