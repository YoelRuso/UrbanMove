---
tipo: servicio
estado: borrador
responsable: Joel
---

# Viajes

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | **Sí** |

## 1. Responsabilidad

Gestiona el inicio y el fin de uso. Calcula duración, zona de origen, zona de destino y coste
preliminar.

## 2. Qué NO hace

- No crea ni cancela reservas: [Reservas](reservas.md).
- No es el lugar de consulta del histórico: [Historial](historial.md).

## 3. Datos de los que es dueño

Viaje: recurso, usuario, inicio, fin, duración, zona de origen, zona de destino y coste
preliminar.

Viaje: `id`, `userId`, `resourceId`, `reservationId`, `status` (`IN_PROGRESS` o `FINISHED`),
`originZoneId`, `destinationZoneId`, `startedAt`, `finishedAt`, `durationSeconds` y
`preliminaryCost` (`amount` y `currency`). Acordado el 4 de diciembre de 2026
([apis-de-servicios.md](apis-de-servicios.md#viajes)).

Coste preliminar: una tarifa fija por cada minuto empezado, 0,20 EUR por defecto
(`urbanmove.rides.tariff.per-minute` y `urbanmove.rides.tariff.currency`). Un viaje de 720 s cuesta
2,40 EUR y uno de 61 s, 0,40 EUR. Lo decidió Joel, como responsable de Viajes, el 5 de diciembre de 2026.
Es preliminar: la facturación, si se hace, queda fuera de Viajes.

## 4. API

Iniciar un viaje (con `reservationId` o solo con `resourceId`, §3.1), finalizarlo con la zona de
destino, consultarlo y listarlo. Endpoints en [apis-de-servicios.md](apis-de-servicios.md#viajes).

Implementado según [viajes.openapi.yaml](../../src/contracts/api/viajes.openapi.yaml). Detalles que el
contrato deja al servicio:

- Iniciar exige rol `USER`. Con reserva: 404 `RESERVATION_NOT_FOUND`, 403 si es de otro usuario,
  400 `RESERVATION_RESOURCE_MISMATCH` si es de otro recurso y 409 `RESERVATION_NOT_ACTIVE` si no está en
  `CONFIRMED` o en `CREATED` sin vencer. Sin reserva: 404 `RESOURCE_NOT_FOUND` y 409
  `RESOURCE_UNAVAILABLE` si Disponibilidad dice que no es reservable.
- La base impide dos viajes en curso con el mismo recurso (409 `RESOURCE_UNAVAILABLE`) y usar una reserva
  en dos viajes (409 `RESERVATION_NOT_ACTIVE`), aunque Reservas aún no la haya marcado como `USED`.
- Finalizar solo lo puede el dueño. Un viaje terminado da 409 `INVALID_STATE` sin llamar a Zonas. Una zona
  que no existe o sin `parkingAllowed` da 400 `ZONE_NOT_ALLOWED`.
- **Autenticación y CORS.** Valida el JWT de Identidad y admite el perfil local de cabeceras, igual que
  [Reservas](reservas.md#4-api).
- Consultar: el dueño o `ADMIN`. Listar: `USER` ve los suyos y `ADMIN`, todos, del más reciente al más
  antiguo.

## 5. Eventos que publica

Eventos del catálogo relacionados con esta responsabilidad: `RideStarted` ("Inicio de uso de un
recurso") y `RideFinished` ("Finalización del viaje y liberación o cambio de estado del recurso").

Publica los dos por su outbox. Payloads en
[contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md).

Implementado: el outbox guarda el sobre completo y `OutboxRelay` lo publica cada segundo en
`urbanmove-viajes-events` (`RIDES_TOPIC_ARN`), en orden y con el atributo `eventType`. Marca cada fila al
publicarla, se para al primer fallo y usa `FOR UPDATE SKIP LOCKED` para varias réplicas.
`RideStarted` lleva `reservationId: null` si no hubo reserva. Los tests validan los dos eventos contra su
JSON Schema.

## 6. Eventos que consume

Ninguno.

## 7. Dependencias de otros servicios

Llamadas síncronas, con timeouts de 1 s de conexión y 2 s de lectura y 2 reintentos (son GET)
([estandares-transversales.md](../06-estandares/estandares-transversales.md)):

| Hacia | Para qué | Si falla |
|---|---|---|
| [Reservas](reservas.md) | Validar dueño y estado al iniciar con reserva | 503 y el usuario reintenta |
| [Disponibilidad](disponibilidad.md) | Iniciar sin reserva | 503 y el usuario reintenta |
| [Catálogo de zonas](catalogo-de-zonas.md) | Validar la zona de destino al finalizar | 503 `ZONES_UNREACHABLE` y el usuario reintenta |

Implementado en `adapter.out.http` (`urbanmove.http.*`): timeouts, 2 reintentos con espera de 100 ms y
200 ms solo ante timeout, error de red o 5xx, y reenvío de `X-Correlation-Id` y de la identidad
(`Authorization` y, en el perfil local, `X-User-Id` y `X-Roles`). Los códigos 503 son
`RESERVATIONS_UNREACHABLE`, `AVAILABILITY_UNREACHABLE` y `ZONES_UNREACHABLE`. URLs: `RESERVATIONS_BASE_URL`,
`AVAILABILITY_BASE_URL` y `ZONES_BASE_URL`. Sin circuit breaker: el acuerdo solo lo pide en Reservas.

Mientras no exista el Catálogo de zonas, en local se usa `src/services/viajes/dev/zonas_falsa.py`.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

Esquema en `src/services/viajes/src/main/resources/db/migration/` (Flyway), con JDBC sin JPA como
[Disponibilidad](disponibilidad.md): tablas `ride`, `idempotency_key` y `outbox`. Índices únicos parciales
`ride_one_in_progress_per_resource` y `ride_one_per_reservation`.

## 9. Decisiones y notas

- Debe poder escalar horizontalmente (§7.2).
- La analítica de demanda no debe bloquear el inicio ni el fin de viaje (§7.2).
- Ejemplo de degradación funcional: permitir finalizar un viaje aunque el servicio de
  recomendaciones no esté disponible (§7.1). UrbanMove no tiene ese servicio: es solo un ejemplo
  del enunciado. Lo acordado: finalizar depende solo de la base de Viajes y del outbox;
  Disponibilidad, Historial y analítica se actualizan por eventos.
- Candidato a vista de componentes en el PDF (§4.2) y a diagrama de secuencia de inicio de viaje.
- La sección 2 menciona la "facturación simulada" como posible data mart; aquí solo se calcula
  un coste preliminar.
- Probado a mano el 5 de diciembre de 2026 con Reservas real, las dobles de Disponibilidad y Zonas, y
  LocalStack: los 23 casos respondieron lo esperado y `RideStarted` y `RideFinished` llegaron a SQS por
  SNS cumpliendo su JSON Schema ([probar-viajes-en-local.md](../07-devops/probar-viajes-en-local.md)).
- Expone `/actuator/metrics` con los contadores Micrometer `rides_started_total` y
  `rides_finished_total` (`service=viajes`), incrementados tras confirmar la transacción para no
  contar repeticiones idempotentes ni rollbacks.
- Falta: borrar las filas publicadas del outbox.

## 10. Relacionado

- [reservas.md](reservas.md)
- [catalogo-de-zonas.md](catalogo-de-zonas.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
- [probar-viajes-en-local.md](../07-devops/probar-viajes-en-local.md)
