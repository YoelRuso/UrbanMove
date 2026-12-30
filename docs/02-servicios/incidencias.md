---
tipo: servicio
estado: borrador
responsable: Oussama
---

# Incidencias

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| No | No |

## 1. Responsabilidad

Registra averías, vandalismo, bloqueos, recursos desaparecidos o incidencias reportadas por
usuarios y mantenimiento.

## 2. Qué NO hace

- No gestiona la retirada ni la reparación: [Órdenes de mantenimiento](ordenes-de-mantenimiento.md).

## 3. Datos de los que es dueño

Incidencia: recurso, tipo, descripción (hasta 500 caracteres), quién la reporta y cuándo, estado y, al
resolverla, quién, cuándo y con qué explicación.

- Tipos: `BREAKDOWN`, `VANDALISM`, `BLOCKED`, `MISSING` y `OTHER`.
- Estados: `REPORTED` y `RESOLVED`. Una incidencia resuelta no se reabre: se reporta otra.

## 4. API

Rutas bajo `/api/v1/incidents`. Contrato:
[incidencias.openapi.yaml](../../src/contracts/api/incidencias.openapi.yaml).

| Método y ruta | Quién | Qué hace |
|---|---|---|
| `POST /` con `resourceId`, `type` y `description` | `USER`, `MAINTENANCE`, `ADMIN` | Reporta. Exige `Idempotency-Key`; con otros datos, 409 `IDEMPOTENCY_KEY_CONFLICT` |
| `GET /{id}` | Quien la reportó, `MAINTENANCE`, `ADMIN` | La consulta; 403 para otro usuario |
| `GET /?status=&resourceId=&page=&size=` | `USER`, `MAINTENANCE`, `ADMIN` | Un usuario solo ve las suyas |
| `POST /{id}/resolve` con `resolution` | `MAINTENANCE`, `ADMIN` | La resuelve; 409 `INVALID_STATE` si ya lo estaba |

## 5. Eventos que publica

`IncidentReported`, a `urbanmove-incidencias-events` (`INCIDENTS_TOPIC_ARN`), con outbox en la misma transacción
que el alta. No está en el catálogo de §6: es una [propuesta](../10-equipo/propuesta-operaciones.md) para que
la [detección de mantenimiento](../04-lambdas/deteccion-de-mantenimiento.md) y Historial la conozcan. No lleva
la descripción, porque el texto libre puede tener datos personales.

## 6. Eventos que consume

Ninguno.

## 7. Dependencias de otros servicios

Ninguna llamada a otros servicios, salvo leer la clave pública de [Identidad](identidad.md); si cae, se sigue
usando la última leída. No comprueba que
el recurso exista.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)), con JDBC: tablas
`incident`, `idempotency_key` y `outbox`.

## 9. Decisiones y notas

- Es opcional, pero se implementa: sin ella nadie puede avisar de una avería y el flujo de mantenimiento
  solo empezaría por batería o por uso.
- Historial debe permitir consultar las incidencias (§4.1): le basta con `IncidentReported`.
- Métrica `incidents_reported_total`, contada tras confirmar la transacción.
- Terminar una orden de mantenimiento no resuelve la incidencia: lo hace una persona, con su explicación.
- Decidido por Oussama, como responsable, el 29 de diciembre de 2026.

## 10. Relacionado

- [ordenes-de-mantenimiento.md](ordenes-de-mantenimiento.md)
- [historial.md](historial.md)
