---
tipo: devops
estado: borrador
responsable: Joel
---

# Spike: Reservas con LocalStack y Terraform

Prueba de humo en la rama `spike/reservas-localstack`. Es una propuesta para el grupo y no cierra
ninguna decisión: los `PENDIENTE` de [entorno-local.md](entorno-local.md),
[infraestructura.md](infraestructura.md) y de la ficha de [Reservas](../02-servicios/reservas.md)
siguen abiertos.

## Qué incluye

| Pieza | Fichero | Nota |
|---|---|---|
| LocalStack y PostgreSQL de Reservas | `docker-compose.yml` | PostgreSQL normal en el puerto 5433, no el RDS del [ADR 0003](../08-adr/0003-una-instancia-rds-con-una-base-de-datos-por-servicio.md) |
| Tópico SNS, cola SQS de un consumidor y DLQ | `src/infra/local/` | Según la propuesta del [ADR 0002](../08-adr/0002-bus-de-eventos-con-sns-y-sqs.md); nombres provisionales |
| Test de humo | `ReservationSmokeTest` | Crea y cancela una reserva y comprueba la fila y los dos eventos del outbox. Disponibilidad es un stub |

No incluye endpoints REST ni el relay outbox→SNS: dependen de decisiones abiertas (ficha §4 y §5).

## Cómo reproducirlo

```bash
docker compose up -d --wait reservas-db
```

```bash
cd src/services/reservas && ./mvnw verify
```

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/reservas SPRING_DATASOURCE_USERNAME=reservas SPRING_DATASOURCE_PASSWORD=reservas ./mvnw spring-boot:run
```

Con el servicio arrancado, `curl localhost:8080/actuator/health` responde `UP` y Flyway crea las tablas
`reservation` y `outbox`.

Para el bus, con el token de LocalStack en `.env`:

```bash
docker compose up -d localstack
```

```bash
terraform -chdir=src/infra/local init && terraform -chdir=src/infra/local apply
```

```bash
aws --endpoint-url http://localhost:4566 --region us-east-1 sns publish --topic-arn "$(terraform -chdir=src/infra/local output -raw reservations_topic_arn)" --message '{"type":"VehicleReserved"}'
```

```bash
aws --endpoint-url http://localhost:4566 --region us-east-1 sqs receive-message --queue-url "$(terraform -chdir=src/infra/local output -raw reservations_queue_url)"
```

El provider de `src/infra/local/` apunta siempre a LocalStack, así que no puede crear nada en AWS.

## Resultado (2026-11-17)

- `mvnw verify`: 14 tests en verde, incluido el de humo.
- Servicio contra el PostgreSQL de compose: arranca, migra y `health` da `UP`.
- Terraform: `validate` y `fmt` correctos. El `apply` contra LocalStack y el paso SNS→SQS **no se han
  comprobado** todavía porque falta el token de LocalStack en `.env`.

## Relacionado

- [entorno-local.md](entorno-local.md)
- [docker-compose-propuesto.md](docker-compose-propuesto.md)
