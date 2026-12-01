---
tipo: evento
estado: borrador
responsable: Joel
---

# Contratos de eventos (propuesto)

Propuesta de Joel para que el grupo la acepte o la cambie. **No está acordada**: las marcas
`> PENDIENTE` de [sobre-comun.md](sobre-comun.md), del [catálogo](README.md) y de
[eventos.md](../06-estandares/eventos.md) siguen abiertas hasta que el grupo decida. El índice de
decisiones está en [propuesta-de-contratos.md](../10-equipo/propuesta-de-contratos.md).

## Sobre común

Los seis campos que exige el enunciado (§6), más el contenido específico dentro de `payload`.

| Campo | Formato propuesto | Para qué sirve |
|---|---|---|
| `eventId` | UUID | Clave de idempotencia: el consumidor descarta los repetidos |
| `eventType` | Nombre del catálogo, por ejemplo `VehicleReserved` | Enrutar y filtrar |
| `schemaVersion` | Entero, empezando en `1` | Versionar el contrato del `payload` |
| `occurredAt` | ISO-8601 en UTC | Momento en que ocurrió el hecho |
| `source` | Servicio o Lambda productor, por ejemplo `reservas` | Saber quién lo emitió |
| `correlationId` | UUID | Seguir un flujo completo entre app, eventos y logs |
| `payload` | Objeto propio de cada evento | Contenido del evento |

```json
{
  "eventId": "7b0f6f0e-3f2e-4a58-9d4a-0a8b9d1f7c11",
  "eventType": "VehicleReserved",
  "schemaVersion": 1,
  "occurredAt": "2026-12-02T09:15:30Z",
  "source": "reservas",
  "correlationId": "c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f",
  "payload": {
    "reservationId": "3d9c1a52-8f0e-4b7a-9c64-2e5f7a8b9c10",
    "userId": "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d",
    "resourceId": "f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f",
    "zoneId": "11112222-3333-4444-5555-666677778888",
    "expiresAt": "2026-12-02T09:30:30Z"
  }
}
```

El `correlationId` lo genera el primer servicio que reciba una petición sin cabecera
`X-Correlation-Id`. Se propaga por esa cabecera en las llamadas síncronas y se copia en cada evento.
No se proponen campos opcionales por ahora.

## Formato del contrato

| Opción | A favor | En contra |
|---|---|---|
| Solo tabla Markdown | Ya existe | No se puede validar en los tests |
| **JSON Schema por evento** | Se valida en Java y en las Lambdas de Python, y se versiona | Un fichero por evento |
| AsyncAPI | Es una ampliación del enunciado (§15) | Más trabajo y lo menos urgente |

Recomendación: JSON Schema en `src/contracts/events/<Evento>.v1.json`, con la tabla del catálogo como
índice. AsyncAPI se puede añadir después encima de esos esquemas.

## Nombres del bus

Sobre el [ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md), que sigue propuesto.

| Recurso | Convención propuesta | Ejemplo |
|---|---|---|
| Tópico SNS | `urbanmove-<dominio>-events` | `urbanmove-reservas-events` |
| Cola SQS de un consumidor | `<consumidor>-<dominio>-queue` | `disponibilidad-reservas-queue` |
| DLQ de esa cola | `<consumidor>-<dominio>-dlq` | `disponibilidad-reservas-dlq` |
| Reintentos antes de la DLQ | `maxReceiveCount = 3` | Valor del spike |

El tiempo de visibilidad queda PENDIENTE hasta que haya un consumidor real.

## Catálogo propuesto

La Lambda de ingesta analítica consume todos los eventos y por eso no aparece como consumidora.

| Evento | Productor | Consumidores | Payload mínimo | Lo confirma |
|---|---|---|---|---|
| `UserRegistered` | Identidad | Perfiles | `userId`, `role` | Oussama y Sergio |
| `VehiclePurchased` | Adquisiciones | Inventario, Disponibilidad | `resourceId`, `resourceType`, `model`, `purchasedAt`, `initialZoneId` | Oussama |
| `VehicleReserved` | Reservas | Disponibilidad, Historial | `reservationId`, `userId`, `resourceId`, `zoneId`, `expiresAt` | Joel |
| `ReservationCancelled` | Reservas | Disponibilidad, Historial | `reservationId`, `userId`, `resourceId`, `zoneId` | Joel |
| `ReservationExpired` | Reservas | Disponibilidad, Historial | `reservationId`, `userId`, `resourceId`, `zoneId` | Joel |
| `RideStarted` | Viajes | Reservas, Disponibilidad, Historial | `rideId`, `userId`, `resourceId`, `reservationId` (nulo si no había reserva), `originZoneId` | Joel |
| `RideFinished` | Viajes | Disponibilidad, Historial, Telemetría (si se implementa) | `rideId`, `userId`, `resourceId`, `originZoneId`, `destinationZoneId`, `durationSeconds`, `preliminaryCost` | Joel |
| `VehicleBatteryLow` | Telemetría, o la Lambda de detección (por decidir) | Disponibilidad, Órdenes de mantenimiento | `resourceId`, `batteryPercent` | Sergio |
| `VehicleWithdrawnForMaintenance` | Órdenes de mantenimiento | Disponibilidad, Historial | `resourceId`, `maintenanceOrderId`, `reason` | Oussama |
| `VehicleReturnedToService` | Órdenes de mantenimiento | Disponibilidad, Historial | `resourceId`, `maintenanceOrderId`, `zoneId` | Oussama |
| `DemandHotspotDetected` | Por decidir: analítica o Lambda de recolocación | Órdenes de recolocación | `zoneId`, `windowStart`, `windowEnd`, `demand`, `available` | Oussama y Sergio |
| `RelocationOrderCreated` | Órdenes de recolocación | Historial | `orderId`, `fromZoneId`, `toZoneId`, `resourceType`, `quantity` | Oussama |
| `RelocationOrderCompleted` | Órdenes de recolocación | Historial | `orderId`, `toZoneId`, `quantity` | Oussama |

## Reglas del payload y de los consumidores

- Los eventos llevan solo identificadores (UUID), nunca datos personales como el correo o el nombre.
- Los campos van en `camelCase` y en inglés, las fechas en ISO-8601 UTC y los valores de un conjunto
  cerrado en `MAYUSCULAS_CON_GUION_BAJO`. `resourceType` toma los valores `BIKE` y `SCOOTER`.
- Un consumidor guarda el `eventId` de cada evento procesado en su propia base de datos y descarta
  los repetidos.
- Un consumidor ignora los campos que no conoce, para que añadir un campo no obligue a subir la
  versión. Quitar o cambiar un campo sí sube `schemaVersion`.
- Un mensaje con una `schemaVersion` que el consumidor no entiende falla y acaba en la DLQ. No se
  descarta en silencio.

## Fuera de la versión 1

- Un evento de confirmación de reserva: no existe en el catálogo y nadie lo consume.
- La baja definitiva del recurso (`RETIRED`) y las transiciones `CHARGING`, `REPAIRING` y
  `READY_FOR_SERVICE`: siguen PENDIENTE hasta que se implemente Mantenimiento.
- El orden por recurso (FIFO): se decide solo si un flujo lo necesita.

## Sin comprobar

El filtro por tipo de evento del ADR 0002 necesita `eventType` como atributo del mensaje SNS. No se ha
comprobado cómo se comporta en LocalStack: el spike solo probó la entrega en bruto, no el filtro, el
paso a la DLQ ni el relay del outbox. Los eventos de Identidad, Adquisiciones, Mantenimiento,
Telemetría y Recolocación son propuestas para que sus responsables las confirmen.

## Relacionado

- [propuesta-de-contratos.md](../10-equipo/propuesta-de-contratos.md)
- [sobre-comun.md](sobre-comun.md)
- [README.md](README.md)
