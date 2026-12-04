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

> PENDIENTE: definir la fórmula del coste preliminar. La propuesta para la versión 1 es una tarifa fija por minuto configurable.

## 4. API

Iniciar un viaje (con `reservationId` o solo con `resourceId`, §3.1), finalizarlo con la zona de
destino, consultarlo y listarlo. Endpoints en [apis-de-servicios.md](apis-de-servicios.md#viajes).

## 5. Eventos que publica

Eventos del catálogo relacionados con esta responsabilidad: `RideStarted` ("Inicio de uso de un
recurso") y `RideFinished` ("Finalización del viaje y liberación o cambio de estado del recurso").

Publica los dos por su outbox. Payloads en
[contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md).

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

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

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

## 10. Relacionado

- [reservas.md](reservas.md)
- [catalogo-de-zonas.md](catalogo-de-zonas.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
