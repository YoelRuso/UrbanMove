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

## 5. Eventos que publica

Ninguno en la versión 1 ([contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)).

> PENDIENTE: decidir si publica un evento al dar de baja un recurso (`RETIRED`).

## 6. Eventos que consume

| Evento | Para qué |
|---|---|
| `VehiclePurchased` | Incorporar un recurso nuevo. Adquisiciones "publica eventos para inventario" (§4.1). |

## 7. Dependencias de otros servicios

Ninguna síncrona: solo recibe `VehiclePurchased` por el bus.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

## 9. Decisiones y notas

> PENDIENTE: decidir si Inventario es el dueño del estado `RETIRED` (baja definitiva).

## 10. Relacionado

- [adquisiciones.md](adquisiciones.md)
- [disponibilidad.md](disponibilidad.md)
- [propiedad-de-datos.md](../01-arquitectura/propiedad-de-datos.md)
