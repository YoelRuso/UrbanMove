---
tipo: estandar
estado: borrador
responsable: PENDIENTE
---

# Estándar de APIs

## Lo que exige el enunciado

- Cada microservicio tiene una API clara y contratos explícitos (§4.1).
- Contratos de APIs REST o equivalentes, mediante OpenAPI, README estructurado o colección de
  peticiones (§4.2).
- La documentación de APIs incluye endpoints, métodos, payloads y códigos de respuesta
  principales (§13.5).
- La rúbrica valora "APIs consistentes" (§16).
- Ampliación: contratos OpenAPI versionados (§15).

## Convenciones

Acordadas por el grupo el 4 de diciembre de 2026. El detalle está en
[estandares-transversales.md](estandares-transversales.md) y las APIs de cada servicio en
[apis-de-servicios.md](../02-servicios/apis-de-servicios.md).

- **Estilo y contrato:** REST con JSON y un OpenAPI 3.1 por servicio en
  `src/contracts/api/<servicio>.openapi.yaml`.
- **Rutas y versionado:** `/api/v1/<recursos-en-plural>` y `/internal/v1/...` para llamadas internas.
  Nombres en inglés, UUID e ISO-8601 en UTC.
- **Errores:** `application/problem+json` con los campos extra `code` y `correlationId`. 400
  validación, 401 sin token, 403 sin permiso, 404 no existe, 409 conflicto o estado inválido y 503
  dependencia no disponible.
- **Paginación:** `page` desde 0 y `size` (20 por defecto, máximo 100). Respuesta con `items`,
  `page`, `size` y `total`.
- **Autenticación:** JWT de Identidad en `Authorization: Bearer`, validado en cada servicio, con los
  roles `USER`, `MAINTENANCE`, `ADMIN` y `SYSTEM`
  ([ADR 0004](../08-adr/0004-autenticacion-con-jwt-propio.md)).
- **Correlación:** cabecera `X-Correlation-Id` en la petición y en la respuesta.
- **Health check:** `GET /actuator/health`.
- **Idempotencia:** cabecera `Idempotency-Key` obligatoria en los POST que crean (reserva y viaje).

> PENDIENTE: decidir cómo se validan los contratos en el pipeline.

## Relacionado

- [02-servicios](../02-servicios/README.md)
- [errores-y-resiliencia.md](errores-y-resiliencia.md)
- [logs-y-observabilidad.md](logs-y-observabilidad.md)
