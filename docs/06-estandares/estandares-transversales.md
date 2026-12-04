---
tipo: estandar
estado: revisado
responsable: Joel
---

# Estándares transversales

Acordado por el grupo (registrado el 4 de diciembre de 2026). [api.md](api.md),
[errores-y-resiliencia.md](errores-y-resiliencia.md),
[logs-y-observabilidad.md](logs-y-observabilidad.md) y la ficha de
[Identidad](../02-servicios/identidad.md) enlazan aquí. La autenticación está además en el
[ADR 0004](../08-adr/0004-autenticacion-con-jwt-propio.md). El índice de decisiones está en [contratos-compartidos.md](../10-equipo/contratos-compartidos.md).

## Autenticación

Identidad emite un JWT firmado con clave asimétrica (RS256) y cada servicio lo valida por su cuenta
con la clave pública que Identidad publica en `/.well-known/jwks.json`. Ningún servicio llama a
Identidad en cada petición. Se elige la primera opción de la tabla.

| Opción | A favor | En contra |
|---|---|---|
| **Identidad propia con JWT firmado** | No depende de AWS ni de LocalStack. Identidad sigue siendo el servicio de autenticación que pide el enunciado. Los servicios validan sin llamarla | Hay que guardar las contraseñas con hash y gestionar la clave de firma |
| Amazon Cognito | Servicio gestionado | Sin comprobar su soporte en LocalStack ni en AWS Academy. Dejaría casi vacío el servicio Identidad |
| Validar cada token llamando a Identidad | Permite revocar al instante | Identidad queda en el camino de todas las peticiones |

El token viaja en `Authorization: Bearer` y lleva `sub` (el `userId`), `roles`, `iss` y `exp`
(15 minutos). Los roles son `USER`, `MAINTENANCE`, `ADMIN` y `SYSTEM`, este último para llamadas
internas. En local, cada servicio puede activar un perfil `local` que acepta las cabeceras
`X-User-Id` y `X-Roles` para trabajar sin Identidad. Ese perfil no debe activarse fuera de local.

## Estilo de API, errores e idempotencia

La rúbrica valora "APIs consistentes" (§16), así que se usa una sola convención.

| Tema | Acuerdo |
|---|---|
| Estilo y contrato | REST con JSON. Un OpenAPI 3.1 por servicio en `src/contracts/api/<servicio>.openapi.yaml` |
| Rutas | `/api/v1/<recursos-en-plural>` y, para llamadas internas, `/internal/v1/...`. Nombres en inglés |
| Identificadores y fechas | UUID e ISO-8601 en UTC |
| Errores | `application/problem+json` (el `ProblemDetail` de Spring) con los campos extra `code` y `correlationId` |
| Códigos HTTP | 400 validación, 401 sin token, 403 sin permiso, 404 no existe, 409 conflicto o estado inválido, 503 dependencia no disponible |
| Paginación | `page` desde 0 y `size` (20 por defecto, máximo 100). Respuesta con `items`, `page`, `size` y `total` |
| Idempotencia | Cabecera `Idempotency-Key` obligatoria en los POST que crean (reserva y viaje). La misma clave devuelve la respuesta original |
| Correlación | Cabecera `X-Correlation-Id` en la petición y en la respuesta |
| Health check | `GET /actuator/health` |

## Resiliencia entre servicios

El enunciado pide al menos cuatro mecanismos de tolerancia a fallos (§7.1). Con el
[ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md) ya hay cinco. Este acuerdo
añade los tres que faltaban en [errores-y-resiliencia.md](errores-y-resiliencia.md).

| Mecanismo | Acuerdo | Dónde |
|---|---|---|
| Timeouts | Conexión 1 s y lectura 2 s | Toda llamada síncrona entre servicios |
| Reintentos | 2 reintentos con espera creciente, solo en GET. Nunca en un POST sin `Idempotency-Key` | Reservas hacia Disponibilidad, y Viajes hacia Reservas y Zonas |
| Circuit breaker | Se abre al fallar el 50 % de 10 llamadas y espera 10 s | Reservas hacia Disponibilidad |
| Fallo cerrado | Si Disponibilidad no responde, Reservas devuelve 503 y no reserva | Reservas |
| Degradación funcional | Finalizar un viaje depende solo de la base de Viajes y del outbox. Disponibilidad, Historial y analítica se actualizan por eventos | Viajes |
| Health checks | `/actuator/health` y reinicio automático del contenedor si falla | Todos los servicios |

Los valores numéricos son puntos de partida, no están medidos. Sin comprobar que Resilience4j
funcione con Spring Boot 4.1.

## Logs y métricas

- **Formato:** JSON por la salida estándar, con el soporte de logs estructurados de Spring Boot.
- **Campos obligatorios:** `timestamp`, `level`, `service`, `correlationId` y `message`. Cuando
  apliquen, también `eventId`, `eventType`, `reservationId`, `rideId` y `resourceId`.
- **Correlación:** un filtro común guarda el `X-Correlation-Id` en el MDC para que salga en cada línea.
- **Qué no se escribe:** tokens, contraseñas ni datos personales (§10).
- **Métricas mínimas** (Micrometer, con la etiqueta `service`): `reservations_created_total`,
  `rides_started_total`, `rides_finished_total`, `resources_available` por zona y
  `maintenance_orders_open`.
- **Herramienta:** CloudWatch al desplegar y `docker compose logs` en local. Sin trazas distribuidas
  en la versión 1.

## Sin gateway en la versión 1

Las apps llaman directamente a cada servicio, con CORS para el origen de la app. Hay menos piezas que
montar, pero cada app conoce la URL de cada servicio y valida el token en cada uno. Se puede añadir un
gateway más adelante sin cambiar los contratos, porque las rutas ya llevan `/api/v1`.

## Relacionado

- [contratos-compartidos.md](../10-equipo/contratos-compartidos.md)
- [api.md](api.md)
- [errores-y-resiliencia.md](errores-y-resiliencia.md)
