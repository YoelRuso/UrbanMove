---
tipo: servicio
estado: borrador
responsable: Oussama
---

# Adquisiciones

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| No | No |

## 1. Responsabilidad

Registra la compra o incorporación de nuevos recursos y publica eventos para inventario y
analítica.

## 2. Qué NO hace

- No mantiene el registro de activos: [Inventario de recursos](inventario-de-recursos.md), que
  consume sus eventos.

## 3. Datos de los que es dueño

Compra (`id`, tipo de recurso, modelo, zona inicial, fecha de compra, quién y cuándo la registró) y los
recursos que incorpora. **Aquí nace el `resourceId`** de cada bicicleta o patinete: los demás servicios lo
reciben en `VehiclePurchased`.

## 4. API

| Método y ruta | Quién | Respuesta |
|---|---|---|
| `POST /api/v1/acquisitions` con `resourceType`, `model`, `quantity` (1 a 100), `initialZoneId` y `purchasedAt` opcional | `MAINTENANCE`, `ADMIN` | 201 con la compra y sus `resourceIds`. Exige `Idempotency-Key`; con otros datos, 409 `IDEMPOTENCY_KEY_CONFLICT`. 400 `INVALID_ACQUISITION` si la fecha es futura |
| `GET /api/v1/acquisitions/{id}` | `MAINTENANCE`, `ADMIN` | 200. 404 `ACQUISITION_NOT_FOUND` |
| `GET /api/v1/acquisitions?page=&size=` | `MAINTENANCE`, `ADMIN` | 200 con una página |

Contrato: [adquisiciones.openapi.yaml](../../src/contracts/api/adquisiciones.openapi.yaml). La zona inicial no
se comprueba, porque el [Catálogo de zonas](catalogo-de-zonas.md) aún no existe.

## 5. Eventos que publica

| Evento | Cuándo |
|---|---|
| `VehiclePurchased` | Al registrar una compra, **uno por recurso** |

La compra y sus eventos se guardan en la misma transacción. `OutboxRelay` los publica cada segundo en
`urbanmove-adquisiciones-events` (`ACQUISITIONS_TOPIC_ARN`).

## 6. Eventos que consume

Ninguno.

## 7. Dependencias de otros servicios

Ninguna llamada a otros servicios, salvo leer la clave pública de [Identidad](identidad.md) para validar el
token. Si Identidad cae se sigue usando la última leída; si no hay ninguna, responde 503 `IDENTITY_UNREACHABLE`.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)), con JDBC como
[Viajes](viajes.md): tablas `acquisition`, `acquired_resource`, `idempotency_key` y `outbox`.

## 9. Decisiones y notas

- Consumidores de `VehiclePurchased` según §4.1: inventario y analítica.
- Se implementa como servicio aparte, no fusionado con Inventario. Es pequeño, pero sin él los recursos solo se
  podían dar de alta publicando el evento a mano. Decidido por Oussama, como responsable, el 29 de diciembre
  de 2026.
- `RequesterResolver` valida el JWT de Identidad y mantiene el perfil local de cabeceras
  (`urbanmove.auth.dev-headers`). Es igual en los cuatro servicios de operaciones.
- Falta: borrar las filas publicadas del outbox.

## 10. Relacionado

- [inventario-de-recursos.md](inventario-de-recursos.md)
- [03-eventos/README.md](../03-eventos/README.md)
