---
tipo: equipo
estado: borrador
responsable: Joel
---

# Propuesta de contratos compartidos

Propuesta de Joel para que el grupo empiece a implementar sin esperar decisiones sueltas. **Nada de
esto está acordado**: las marcas `> PENDIENTE` de las fichas siguen abiertas y solo se sustituyen
cuando el grupo decida (ver [acuerdos.md](acuerdos.md)). Once decisiones las toma el grupo y cuatro las
toma Joel, que informa antes de implementarlas.

## Decisiones

| # | Decisión | Propuesta | Decide | Detalle |
|---|---|---|---|---|
| 1 | Sobre común de los eventos | JSON con siete campos | Grupo | [eventos](../03-eventos/contratos-de-eventos-propuesto.md) |
| 2 | Formato del contrato de eventos | JSON Schema por evento en `src/contracts/events/` | Grupo | [eventos](../03-eventos/contratos-de-eventos-propuesto.md) |
| 3 | Catálogo de eventos | Productor, consumidores y payload de los 13 eventos | Grupo | [eventos](../03-eventos/contratos-de-eventos-propuesto.md) |
| 4 | Nombres del bus y reintentos | Tópicos `urbanmove-<dominio>-events` y `maxReceiveCount = 3` | Grupo | [eventos](../03-eventos/contratos-de-eventos-propuesto.md) |
| 5 | Quién publica `ReservationExpired` | Reservas. Una Lambda programada cada minuto llama a un endpoint interno | Grupo | [estado y reservas](../01-arquitectura/estado-y-reservas-propuesto.md) |
| 6 | ADR 0001 a 0003 | Pasar de propuesto a aceptado | Grupo | [08-adr](../08-adr/README.md) |
| 7 | Autenticación | Identidad propia con JWT firmado y validación local en cada servicio | Grupo | [estándares](../06-estandares/estandares-transversales-propuestos.md) |
| 8 | Estilo de API, errores e idempotencia | REST con OpenAPI, `problem+json` e `Idempotency-Key` | Grupo | [estándares](../06-estandares/estandares-transversales-propuestos.md) |
| 9 | Resiliencia entre servicios | Timeouts, reintentos solo en GET, circuit breaker y fallo cerrado | Grupo | [estándares](../06-estandares/estandares-transversales-propuestos.md) |
| 10 | Logs y métricas | Logs JSON con `correlationId` y cinco métricas mínimas | Grupo | [estándares](../06-estandares/estandares-transversales-propuestos.md) |
| 11 | Gateway | Sin gateway ni BFF en la versión 1 | Grupo | [estándares](../06-estandares/estandares-transversales-propuestos.md) |
| 12 | Dueño del estado operativo del recurso | Disponibilidad. Inventario queda con el activo y su estado administrativo | Joel | [estado y reservas](../01-arquitectura/estado-y-reservas-propuesto.md) |
| 13 | Mecanismo contra la doble reserva | Restricción única parcial en PostgreSQL | Joel | [estado y reservas](../01-arquitectura/estado-y-reservas-propuesto.md) |
| 14 | Estados de la reserva | `CREATED`, `CONFIRMED`, `CANCELLED`, `EXPIRED` y `USED` | Joel | [estado y reservas](../01-arquitectura/estado-y-reservas-propuesto.md) |
| 15 | APIs de Reservas, Viajes, Disponibilidad, Inventario y Zonas | Endpoints, roles y errores de cada servicio | Joel | [APIs](../02-servicios/apis-de-servicios-propuestas.md) |

## Qué no está comprobado

- La propuesta se basa en los ficheros del vault a 1 de diciembre de 2026. No se ha contrastado de
  nuevo con el enunciado.
- El filtro de SNS por `eventType` no se ha probado en LocalStack. El spike
  ([spike-reservas-localstack.md](../07-devops/spike-reservas-localstack.md)) solo probó la entrega en
  bruto, no el filtro, ni el paso a la DLQ, ni el relay del outbox.
- Los valores de timeouts, reintentos y circuit breaker son puntos de partida, no están medidos.
  Resilience4j no se ha comprobado con Spring Boot 4.1.
- Cognito no se ha comprobado en LocalStack ni en AWS Academy, y por eso no se recomienda.
- Los eventos y las APIs de Identidad, Adquisiciones, Mantenimiento, Telemetría y Recolocación son
  propuestas que deben confirmar Oussama y Sergio.

## Próximos pasos

1. Reunión de una hora para decidir las once decisiones del grupo.
2. Lo acordado se lleva al vault en un PR: se sustituyen las marcas `> PENDIENTE` de
   [sobre-comun.md](../03-eventos/sobre-comun.md), del [catálogo](../03-eventos/README.md), de
   [estados-recurso.md](../01-arquitectura/estados-recurso.md), de [api.md](../06-estandares/api.md) y de
   las fichas afectadas, y se crea `src/contracts/` con los esquemas y los OpenAPI.
3. Las decisiones arquitectónicas (autenticación, estado del recurso) generan además un
   [ADR](../08-adr/README.md).

## Relacionado

- [acuerdos.md](acuerdos.md)
- [reparto.md](reparto.md)
