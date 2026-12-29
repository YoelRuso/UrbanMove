---
tipo: estandar
estado: borrador
responsable: PENDIENTE
---

# Errores, tolerancia a fallos y escalabilidad (§7)

El diseño debe explicar cómo se comporta el sistema ante fallos parciales. No se espera una
solución perfecta, pero sí decisiones conscientes.

## Mecanismos de tolerancia a fallos (§7.1)

Hay que incorporar **al menos cuatro**:

| Mecanismo | ¿Se usa? | Dónde |
|---|---|---|
| Reintentos controlados para llamadas o procesamiento de eventos | Sí | Reentrega de SQS a cada consumidor antes de pasar a la DLQ ([ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)) |
| Colas o tópicos para desacoplar microservicios y evitar pérdida de eventos | Sí | Tópicos SNS por dominio y una cola SQS por consumidor ([ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)) |
| Dead-letter queue o almacenamiento de eventos fallidos para su revisión | Sí | Una DLQ por cola de consumidor ([ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)) |
| Operaciones idempotentes para evitar duplicados al reprocesar mensajes | Sí | Consumidores que descartan los eventos repetidos por su identificador ([ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)) |
| Timeouts y gestión explícita de errores entre microservicios | Sí | Timeouts, reintentos solo en GET, circuit breaker de Reservas hacia Disponibilidad y fallo cerrado con 503 ([estandares-transversales.md](estandares-transversales.md)) |
| Degradación funcional (p. ej. finalizar un viaje aunque un servicio secundario no esté disponible; el enunciado cita uno de recomendaciones, que UrbanMove no tiene) | Sí | Finalizar un viaje depende solo de la base de Viajes y del outbox; Disponibilidad, Historial y analítica se actualizan por eventos |
| Health checks en microservicios y reinicio automático de contenedores | Sí | `GET /actuator/health` y reinicio automático del contenedor en todos los servicios |
| Persistencia de eventos críticos antes de ejecutar procesamiento secundario | Sí | Outbox transaccional en los productores ([ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)) |

Con el ADR 0002 aceptado y los [estándares transversales](estandares-transversales.md) acordados el
4 de diciembre de 2026, se usan los ocho mecanismos: el doble del mínimo de cuatro.

## Escenarios de fallo (§7.1, §11.5)

El informe incluye **al menos dos** escenarios de fallo probados o simulados. Ejemplos del
enunciado: caída del servicio de historial, error al procesar una orden de mantenimiento, o
fallo temporal de la Lambda que actualiza data marts.

| Escenario | Componente | Comportamiento esperado | Evidencia |
|---|---|---|---|
| PENDIENTE | PENDIENTE | PENDIENTE | PENDIENTE |
| PENDIENTE | PENDIENTE | PENDIENTE | PENDIENTE |

> PENDIENTE: elegir los dos (o más) escenarios de fallo. Uno se demuestra en el [flujo de fallo controlado](../09-flujos/flujo-fallo-controlado.md).

## Escalabilidad (§7.2)

Hay que justificar cómo escalan las partes con más carga:

- La app de usuarios y los servicios de reservas y viajes deben poder escalar horizontalmente.
- Las Lambdas deben poder procesar eventos en paralelo.
- El Data Lake debe almacenar eventos particionados para crecer por volumen y tiempo.
- Los data marts deben poder recalcularse de forma incremental o por ventanas temporales.
- La analítica de demanda no debe bloquear las operaciones principales de reserva, inicio o fin
  de viaje.

> PENDIENTE: definir cómo se configura el escalado horizontal (réplicas, autoescalado, concurrencia de Lambdas).

## Cuellos de botella (§7.2)

Hay que identificar **al menos dos** cuellos de botella probables y proponer una estrategia
concreta para mitigarlos.

| Cuello de botella | Estrategia de mitigación |
|---|---|
| PENDIENTE | PENDIENTE |
| PENDIENTE | PENDIENTE |

> PENDIENTE: identificar los dos cuellos de botella y su mitigación.

## Normas de gestión de errores

- **Valores por defecto:** conexión 1 s y lectura 2 s; 2 reintentos con espera creciente, solo en
  GET; circuit breaker que se abre al fallar el 50 % de 10 llamadas y espera 10 s. Son puntos de
  partida sin medir ([estandares-transversales.md](estandares-transversales.md)).
- **Eventos:** tres intentos antes de la DLQ (`maxReceiveCount = 3`).

> PENDIENTE: definir cómo se reprocesa un evento desde la DLQ.

## Relacionado

- [logs-y-observabilidad.md](logs-y-observabilidad.md)
- [06-estandares/eventos.md](eventos.md)
- [rubrica.md](../00-proyecto/rubrica.md)
