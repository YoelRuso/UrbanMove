---
tipo: estandar
estado: borrador
responsable: PENDIENTE
---

# Logs y observabilidad (§10)

La observabilidad debe permitir diagnosticar un flujo completo desde la app de usuarios o de
mantenimiento hasta los eventos y los data marts.

## Mínimos (§10)

- [ ] Logs estructurados con identificador de correlación.
- [ ] Métricas de reservas, viajes, recursos disponibles y órdenes de mantenimiento.
- [ ] Evidencia de eventos enviados y consumidos.
- [ ] Consulta o captura de algún data mart generado.
- [ ] Dashboard operativo con indicadores funcionales y técnicos, actualizados durante la
      demostración.

## Requisitos relacionados

- El dashboard muestra indicadores de salud: servicios activos, errores recientes o eventos
  fallidos (§3.3).
- Health checks, reinicios automáticos o alarmas para detectar fallos (§9).
- En el fallo controlado, el sistema registra el error con identificador de correlación (§11.5).
- No se imprimen credenciales ni secretos en los logs (§10).
- Entregable: evidencia de observabilidad con logs, métricas, trazas, paneles o capturas
  explicadas (§13.12).
- Pregunta de defensa: "¿Cómo se diagnostica un fallo entre microservicios?" (§18).

## Normas

Acordadas por el grupo el 4 de diciembre de 2026 (detalle en
[estandares-transversales.md](estandares-transversales.md)):

- **Formato:** JSON por la salida estándar, con los logs estructurados de Spring Boot. Campos
  obligatorios `timestamp`, `level`, `service`, `correlationId` y `message`; cuando apliquen,
  `eventId`, `eventType`, `reservationId`, `rideId` y `resourceId`.
- **Correlación:** un filtro común guarda el `X-Correlation-Id` en el MDC.
- **Herramienta:** CloudWatch al desplegar y `docker compose logs` en local. Sin trazas distribuidas
  en la versión 1.
- **Métricas mínimas** (Micrometer, etiqueta `service`): `reservations_created_total`,
  `rides_started_total`, `rides_finished_total`, `resources_available` por zona y
  `maintenance_orders_open`.

> PENDIENTE: definir alarmas, si las hay.

> PENDIENTE: definir cómo se evidencian los eventos enviados y consumidos.

## Relacionado

- [sobre-comun.md](../03-eventos/sobre-comun.md)
- [apps-cliente.md](../01-arquitectura/apps-cliente.md)
- [11-evidencias/README.md](../11-evidencias/README.md)
