---
tipo: servicio
estado: borrador
responsable: Joel
---

# Reservas

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | **Sí** |

## 1. Responsabilidad

Crea, confirma, cancela y expira reservas. Controla que un recurso no se reserve dos veces.

## 2. Qué NO hace

- No gestiona el uso del recurso (inicio y fin): [Viajes](viajes.md).
- No decide de forma global qué recursos son reservables: [Disponibilidad](disponibilidad.md).
- No es el lugar de consulta del histórico: [Historial](historial.md).

## 3. Datos de los que es dueño

Reserva: `id`, `userId`, `resourceId`, `zoneId`, `status`, `createdAt`, `expiresAt`, `confirmedAt` y
`cancelledAt`. Estados `CREATED`, `CONFIRMED`, `CANCELLED`, `EXPIRED` y `USED`; una reserva está
activa en `CREATED` y `CONFIRMED`. Acordado el 4 de diciembre de 2026: ver
[estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md).

## 4. API

Crear, consultar, listar, confirmar y cancelar reservas, y un endpoint interno de expiración para la
Lambda. Endpoints, roles y errores en [apis-de-servicios.md](apis-de-servicios.md#reservas).

## 5. Eventos que publica

Eventos del catálogo relacionados con esta responsabilidad: `VehicleReserved`,
`ReservationCancelled` y `ReservationExpired`.

Publica los tres por su outbox, también `ReservationExpired`. Confirmar no emite evento: no está en
el catálogo y nadie lo consume. Payloads en
[contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md).

## 6. Eventos que consume

`RideStarted`, que pasa la reserva a `USED` cuando el viaje se inicia con reserva.

## 7. Dependencias de otros servicios

Al crear, consulta `GET /api/v1/availability/{resourceId}` de [Disponibilidad](disponibilidad.md).
Timeouts de 1 s de conexión y 2 s de lectura, 2 reintentos (es un GET) y circuit breaker. Si
Disponibilidad no responde, falla cerrado: 503 `AVAILABILITY_UNREACHABLE` y no se reserva
([estandares-transversales.md](../06-estandares/estandares-transversales.md)).

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

Esquema provisional en `src/services/reservas/src/main/resources/db/migration/V1__reservation_and_outbox.sql`
(Flyway): tabla `reservation` y tabla `outbox`, que se escribe en la misma transacción que la reserva.
Cambiará cuando se decida el modelo de datos (§3).

## 9. Decisiones y notas

- El código va en inglés y la documentación en español
  ([idioma-del-codigo.md](../06-estandares/idioma-del-codigo.md)).
- Estructura hexagonal según la Opción 1 y el diagrama
  [reservas-por-dentro.html](../01-arquitectura/diagramas/reservas-por-dentro.html), en el paquete
  `com.urbanmove.reservations` (el diagrama aún usa los nombres en español):
  - `domain`: agregado `Reservation`, `ReservationStatus`, `ReservationEvent` e identificadores. Java puro.
  - `application`: puerto de entrada `ReservationUseCases`, puertos de salida `ReservationRepository`,
    `ResourceGateway` y `EventPublisher`, y `ReservationService`. Java puro.
  - `adapter.out.persistence` (JPA), `adapter.out.outbox` (escribe el outbox; el relay a SNS está
    pendiente), `adapter.out.http` (`AvailabilityClient`, sin implementar hasta decidir §7),
    `adapter.in.rest` (`ReservationController`, sin endpoints hasta decidir §4) y `adapter.in.sqs`
    (vacío hasta decidir §6).
  - `config`: conecta puertos y adaptadores y envuelve cada caso de uso en una transacción.
  - El test `HexagonalRulesTest` falla si `domain` o `application` importan Spring, JPA, AWS o
    los adaptadores.
- Lo implementado en el esqueleto es provisional: transiciones de estado, eventos `VehicleReserved` al
  crear y `ReservationCancelled` al cancelar, y validez de 15 minutos (`urbanmove.reservations.validity`).
  Falta adaptarlo a lo acordado.
- Debe poder escalar horizontalmente (§7.2).
- Candidato a vista de componentes en el PDF (§4.2) y a diagrama de secuencia de reserva.
- La expiración la dispara cada minuto la Lambda
  [Expiración de reservas](../04-lambdas/expiracion-de-reservas.md), que llama al endpoint interno.
- Preguntas de defensa: cómo se evita la doble reserva y qué ocurre cuando una reserva caduca
  (§18).

- Doble reserva: restricción única parcial sobre el recurso, solo para reservas activas. Expiración a
  los 15 minutos de crearse, configurable. Acordado el 4 de diciembre de 2026
  ([estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md)).

## 10. Relacionado

- [disponibilidad.md](disponibilidad.md)
- [viajes.md](viajes.md)
- [expiracion-de-reservas.md](../04-lambdas/expiracion-de-reservas.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
