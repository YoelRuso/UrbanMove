---
tipo: devops
estado: borrador
responsable: Joel
---

# Probar Viajes a mano en local

Cómo arrancar [Viajes](../02-servicios/viajes.md) junto a Reservas y ver los eventos llegar a SQS por
SNS en LocalStack. Probado así el 5 de diciembre de 2026: todas las respuestas fueron las esperadas y los
eventos cumplían su JSON Schema.

## Qué se usa

| Pieza | Puerto | Cómo |
|---|---|---|
| LocalStack (SNS y SQS) | 4566 | `docker compose up -d localstack`, desde la raíz, con el `.env` |
| Reservas real | 8081 | `spring-boot:test-run`, con un PostgreSQL temporal de Testcontainers |
| Disponibilidad falsa | 8082 | `src/services/reservas/dev/disponibilidad_falsa.py`. La usan Reservas y Viajes |
| Viajes | 8083 | `spring-boot:test-run`, con su propio PostgreSQL temporal |
| Zonas falsa | 8084 | `src/services/viajes/dev/zonas_falsa.py` |

Las dos dobles responden según cómo empiece el identificador: `00000000` da 404, `11111111` da "no
reservable" o "no se puede aparcar", y `99999999` da 500. Cualquier otro valor es válido.

## Preparar el bus

El tópico `urbanmove-viajes-events` lo crea Terraform (`terraform apply` en `src/infra/local`). Para
leer sus eventos se añade a mano una cola de prueba suscrita:

```bash
A="docker exec localstack awslocal"
T=arn:aws:sns:us-east-1:000000000000:urbanmove-viajes-events
Q=$($A sqs create-queue --queue-name prueba-viajes-queue --query QueueUrl --output text)
QA=$($A sqs get-queue-attributes --queue-url $Q --attribute-names QueueArn --query Attributes.QueueArn --output text)
$A sns subscribe --topic-arn $T --protocol sqs --notification-endpoint $QA --attributes RawMessageDelivery=true
```

## Arrancar

Cada comando en su terminal:

```bash
python src/services/reservas/dev/disponibilidad_falsa.py 8082
python src/services/viajes/dev/zonas_falsa.py 8084
```

```bash
cd src/services/reservas
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--server.port=8081 --urbanmove.auth.dev-headers=true --urbanmove.outbox.relay.enabled=false"
```

```bash
cd src/services/viajes
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test SPRING_CLOUD_AWS_SNS_ENDPOINT=http://localhost:4566 \
  ./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--server.port=8083 --urbanmove.auth.dev-headers=true --urbanmove.outbox.relay.enabled=true"
```

`--urbanmove.outbox.relay.enabled=true` hace falta: `spring-boot:test-run` carga la configuración de los
tests, que apaga el relay. Sin él, los eventos se quedan en el outbox y no llegan a SNS.

## Peticiones

Con Git Bash. En PowerShell, usar `curl.exe` en lugar de `curl`.

```bash
R=http://localhost:8081; V=http://localhost:8083; J="-H Content-Type:application/json"
ANA="-H X-User-Id:aaaaaaaa-0000-4000-8000-000000000001 -H X-Roles:USER"
LUIS="-H X-User-Id:bbbbbbbb-0000-4000-8000-000000000002 -H X-Roles:USER"
R1=5a1e0000-0000-4000-8000-0000000000a1; ZONA=22223333-4444-4555-8666-777788889999

# Ana reserva R1 en Reservas: guarda el "id" en RES.
curl -X POST $R/api/v1/reservations $ANA $J -H Idempotency-Key:res-1 -d "{\"resourceId\":\"$R1\"}"
# Luis intenta usar la reserva de Ana: 403. Ana inicia con ella: 201 (guarda el "id" en VIAJE).
curl -X POST $V/api/v1/rides $LUIS $J -H Idempotency-Key:v-0 -d "{\"resourceId\":\"$R1\",\"reservationId\":\"$RES\"}"
curl -X POST $V/api/v1/rides $ANA $J -H Idempotency-Key:v-1 -d "{\"resourceId\":\"$R1\",\"reservationId\":\"$RES\"}"
# La misma clave devuelve el mismo viaje; otra clave con la misma reserva da 409 RESERVATION_NOT_ACTIVE.
# Sin reserva: {"resourceId":"..."}. 11111111-... da 409, 00000000-... da 404 y 99999999-... da 503.
# Finalizar: 11111111-... da 400 ZONE_NOT_ALLOWED, 99999999-... da 503 ZONES_UNREACHABLE.
curl -X POST $V/api/v1/rides/$VIAJE/finish $ANA $J -d "{\"destinationZoneId\":\"$ZONA\"}"
curl "$V/api/v1/rides?status=FINISHED" $ANA
```

Los 503 llegan después de 2 reintentos, que se ven en el log como `retry 1 of 2` y `retry 2 of 2`.

## Ver los eventos en SQS

```bash
docker exec localstack awslocal sqs receive-message --max-number-of-messages 10 \
  --queue-url http://sqs.us-east-1.localstack:4566/000000000000/prueba-viajes-queue --message-attribute-names All
```

Cada viaje iniciado deja un `RideStarted` (con `reservationId: null` si empezó sin reserva) y cada viaje
terminado, un `RideFinished`. Los dos llevan el atributo `eventType` y el `correlationId` de la petición.

## Relacionado

- [probar-reservas-en-local.md](probar-reservas-en-local.md)
- [entorno-local.md](entorno-local.md)
