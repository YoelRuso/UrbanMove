---
tipo: equipo
estado: revisado
responsable: Joel
---

# Contratos compartidos

Joel propuso estos contratos para que el grupo pudiera implementar sin esperar decisiones sueltas, y el
grupo los aprobó sin cambios (registrado el 4 de diciembre de 2026). Once decisiones eran del grupo y
cuatro de Joel, que las presentó antes de implementarlas. Las marcas `> PENDIENTE` que cubren se han
sustituido en las fichas; las que no cubren siguen abiertas.

## Decisiones

| # | Decisión | Acuerdo | Decide | Detalle |
|---|---|---|---|---|
| 1 | Sobre común de los eventos | JSON con siete campos | Grupo | [eventos](../03-eventos/contratos-de-eventos.md) |
| 2 | Formato del contrato de eventos | JSON Schema por evento en `src/contracts/events/` | Grupo | [eventos](../03-eventos/contratos-de-eventos.md) |
| 3 | Catálogo de eventos | Productor, consumidores y payload de los 13 eventos | Grupo | [eventos](../03-eventos/contratos-de-eventos.md) |
| 4 | Nombres del bus y reintentos | Tópicos `urbanmove-<dominio>-events` y `maxReceiveCount = 3` | Grupo | [eventos](../03-eventos/contratos-de-eventos.md) |
| 5 | Quién publica `ReservationExpired` | Reservas. Una Lambda programada cada minuto llama a un endpoint interno | Grupo | [estado y reservas](../01-arquitectura/estado-y-reservas.md) |
| 6 | ADR 0001 a 0003 | Pasan de propuesto a aceptado | Grupo | [08-adr](../08-adr/README.md) |
| 7 | Autenticación | Identidad propia con JWT firmado y validación local en cada servicio | Grupo | [estándares](../06-estandares/estandares-transversales.md), [ADR 0004](../08-adr/0004-autenticacion-con-jwt-propio.md) |
| 8 | Estilo de API, errores e idempotencia | REST con OpenAPI, `problem+json` e `Idempotency-Key` | Grupo | [estándares](../06-estandares/estandares-transversales.md) |
| 9 | Resiliencia entre servicios | Timeouts, reintentos solo en GET, circuit breaker y fallo cerrado | Grupo | [estándares](../06-estandares/estandares-transversales.md) |
| 10 | Logs y métricas | Logs JSON con `correlationId` y cinco métricas mínimas | Grupo | [estándares](../06-estandares/estandares-transversales.md) |
| 11 | Gateway | Sin gateway ni BFF en la versión 1 | Grupo | [estándares](../06-estandares/estandares-transversales.md) |
| 12 | Dueño del estado operativo del recurso | Disponibilidad. Inventario queda con el activo y su estado administrativo | Joel | [estado y reservas](../01-arquitectura/estado-y-reservas.md), [ADR 0005](../08-adr/0005-disponibilidad-duena-del-estado-operativo.md) |
| 13 | Mecanismo contra la doble reserva | Restricción única parcial en PostgreSQL | Joel | [estado y reservas](../01-arquitectura/estado-y-reservas.md) |
| 14 | Estados de la reserva | `CREATED`, `CONFIRMED`, `CANCELLED`, `EXPIRED` y `USED` | Joel | [estado y reservas](../01-arquitectura/estado-y-reservas.md) |
| 15 | APIs de Reservas, Viajes, Disponibilidad, Inventario y Zonas, y mínimo de Identidad | Endpoints, roles y errores de cada servicio | Joel | [APIs](../02-servicios/apis-de-servicios.md) |

## Qué no está comprobado

Aprobar el contrato no prueba que funcione. Sigue sin comprobar:

- El contraste de nuevo con el enunciado: los contratos se basan en el vault a 1 de diciembre de 2026.
- El filtro de SNS por `eventType` en LocalStack, el paso a la DLQ y el relay del outbox. El spike
  ([spike-reservas-localstack.md](../07-devops/spike-reservas-localstack.md)) solo probó la entrega en
  bruto.
- Los valores de timeouts, reintentos y circuit breaker: son puntos de partida, no están medidos.
  Resilience4j no se ha comprobado con Spring Boot 4.1.
- Cognito no se ha comprobado en LocalStack ni en AWS Academy; por eso se descartó.

## Contratos en el código

Los esquemas de los 13 eventos y los OpenAPI de Reservas, Viajes, Disponibilidad, Inventario, Zonas
e Identidad están en [src/contracts/](../../src/contracts/README.md). Ese README recoge los detalles que
hubo que concretar al escribirlos y que confirman sus responsables.

## Relacionado

- [acuerdos.md](acuerdos.md)
- [reparto.md](reparto.md)
