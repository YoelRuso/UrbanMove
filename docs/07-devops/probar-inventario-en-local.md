---
tipo: devops
estado: borrador
responsable: Joel
---

# Probar Inventario a mano en local

Cómo arrancar [Inventario](../02-servicios/inventario-de-recursos.md) contra LocalStack y darle de alta
activos publicando `VehiclePurchased` en el tópico de Adquisiciones, como lo haría el productor real.
Probado así el 5 de diciembre de 2026: todas las respuestas y los logs fueron los esperados.

## Qué se usa

| Pieza | Puerto | Cómo |
|---|---|---|
| LocalStack (SNS y SQS) | 4566 | `docker compose up -d localstack`, desde la raíz, con el `.env` |
| Inventario | 8085 | `spring-boot:test-run`, con un PostgreSQL temporal de Testcontainers |

## Preparar el bus

El tópico `urbanmove-adquisiciones-events`, la cola `inventario-adquisiciones-queue`, su DLQ y la
suscripción están en Terraform (`src/infra/local/bus-adquisiciones.tf`). Solo contra LocalStack:

```bash
cd src/infra/local
terraform init && terraform apply
```

## Arrancar

```bash
cd src/services/inventario
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test SPRING_CLOUD_AWS_SQS_ENDPOINT=http://localhost:4566 \
  ./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--server.port=8085 --urbanmove.auth.dev-headers=true --urbanmove.events.sqs.enabled=true"
```

`--urbanmove.events.sqs.enabled=true` hace falta: `spring-boot:test-run` carga la configuración de los
tests, que apaga el listener.

## Peticiones

Con Git Bash, desde la raíz. Se publica el ejemplo del contrato cambiando el recurso y el `eventId`.

```bash
T=arn:aws:sns:us-east-1:000000000000:urbanmove-adquisiciones-events
EX=$(cat src/contracts/events/examples/VehiclePurchased.json)
R1=5a1e0000-0000-4000-8000-0000000000b1
msg() { echo "$EX" | sed -e "s/7b0f6f0e-3f2e-4a58-9d4a-000000000001/$2/" -e "s/f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f/$1/"; }
pub() { docker exec localstack awslocal sns publish --topic-arn $T --message "$1"; }
H="-H X-User-Id:aaaaaaaa-0000-4000-8000-000000000001"

# Alta y consulta: 200 con el activo ACTIVE.
pub "$(msg $R1 00000000-0000-4000-8000-0000000000e1)"
curl $H -H X-Roles:MAINTENANCE localhost:8085/api/v1/assets/$R1
# El mismo mensaje otra vez: se descarta ("Discarded duplicate" en el log) y sigue habiendo un activo.
pub "$(msg $R1 00000000-0000-4000-8000-0000000000e1)"
curl $H -H X-Roles:ADMIN "localhost:8085/api/v1/assets?type=SCOOTER&status=ACTIVE"
# El mismo recurso con otro eventId: falla tres veces y acaba en la DLQ.
pub "$(msg $R1 00000000-0000-4000-8000-0000000000e2)"
# Errores: USER da 403, sin cabeceras 401, un activo que no existe 404 ASSET_NOT_FOUND, status=RETIRED 400.
curl $H -H X-Roles:USER localhost:8085/api/v1/assets/$R1
```

## Ver la DLQ

Con el tiempo de visibilidad de 30 s, el mensaje llega a la DLQ al minuto y medio aproximadamente:

```bash
docker exec localstack awslocal sqs receive-message --wait-time-seconds 5 \
  --queue-url http://sqs.us-east-1.localhost.localstack.cloud:4566/000000000000/inventario-adquisiciones-dlq
```

En el log de Inventario, cada evento deja una línea con su `correlationId`: `Applied`, `Discarded
duplicate` o un `WARN Failed ...` por intento.

## Relacionado

- [entorno-local.md](entorno-local.md)
- [probar-viajes-en-local.md](probar-viajes-en-local.md)
