---
tipo: devops
estado: borrador
responsable: Joel
---

# Probar el flujo de usuario en local

Recorre el [flujo de usuario](../09-flujos/flujo-usuario.md) con Disponibilidad, Reservas y Viajes
reales, unidos por SNS y SQS en LocalStack. Probado así el 8 de diciembre de 2026: todos los estados
fueron los de la tabla, sin avisos en los logs y con las DLQ vacías.

## Preparar

Desde la raíz, con Docker arrancado y el `.env`:

```bash
docker compose up -d localstack
terraform -chdir=src/infra/local init
terraform -chdir=src/infra/local apply
```

Si `apply` falla con `QueueAlreadyExists`, hay colas creadas a mano en una prueba anterior: se borran
con `awslocal sqs delete-queue` (se pierden sus mensajes) y se repite.

## Arrancar

Cada comando en su terminal, con Git Bash:

```bash
python src/services/viajes/dev/zonas_falsa.py 8084
```

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test SPRING_CLOUD_AWS_SQS_ENDPOINT=http://localhost:4566
cd src/services/disponibilidad
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--server.port=8082 --urbanmove.auth.dev-headers=true --urbanmove.events.sqs.enabled=true"
```

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test SPRING_CLOUD_AWS_SQS_ENDPOINT=http://localhost:4566 SPRING_CLOUD_AWS_SNS_ENDPOINT=http://localhost:4566
cd src/services/reservas
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--server.port=8081 --urbanmove.auth.dev-headers=true --urbanmove.events.sqs.enabled=true --urbanmove.outbox.relay.enabled=true"
```

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test SPRING_CLOUD_AWS_SNS_ENDPOINT=http://localhost:4566
cd src/services/viajes
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--server.port=8083 --urbanmove.auth.dev-headers=true --urbanmove.outbox.relay.enabled=true"
```

## Recorrer el flujo

Desde la raíz. Primero se da de alta un recurso publicando `VehiclePurchased`:

```bash
R1=$(python -c 'import uuid; print(uuid.uuid4())')
MSG=$(sed -e "s/f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f/$R1/" -e "s/7b0f6f0e-3f2e-4a58-9d4a-000000000001/$(python -c 'import uuid; print(uuid.uuid4())')/" src/contracts/events/examples/VehiclePurchased.json)
docker exec localstack awslocal sns publish --topic-arn arn:aws:sns:us-east-1:000000000000:urbanmove-adquisiciones-events --message "$MSG"

ANA="-H X-User-Id:aaaaaaaa-0000-4000-8000-000000000001 -H X-Roles:USER"
J="-H Content-Type:application/json"; ZONA=11112222-3333-4444-5555-666677778888
estado() { curl -s $ANA localhost:8082/api/v1/availability/$R1; echo; }

estado
curl -X POST localhost:8081/api/v1/reservations $ANA $J -H Idempotency-Key:r-$R1 -d "{\"resourceId\":\"$R1\"}"
RES=<id de la reserva>
estado
curl -X POST localhost:8083/api/v1/rides $ANA $J -H Idempotency-Key:v-$R1 -d "{\"resourceId\":\"$R1\",\"reservationId\":\"$RES\"}"
VIAJE=<id del viaje>
estado
curl $ANA localhost:8081/api/v1/reservations/$RES
curl -X POST localhost:8083/api/v1/rides/$VIAJE/finish $ANA $J -d "{\"destinationZoneId\":\"$ZONA\"}"
estado
```

Los cambios llegan por eventos: pueden tardar un par de segundos.

| Paso | Recurso en Disponibilidad | Reserva | Evento |
|---|---|---|---|
| Alta | `AVAILABLE` | — | `VehiclePurchased` |
| Reservar | `RESERVED` | `CREATED` | `VehicleReserved` |
| Iniciar el viaje | `IN_USE` | `USED` | `RideStarted` |
| Finalizar | `AVAILABLE` | `USED` | `RideFinished` |

Cancelar una reserva (`POST .../reservations/$RES/cancel`) devuelve el recurso a `AVAILABLE` con
`ReservationCancelled`.

## Qué no cubre

Zonas es una doble, la identidad va por cabeceras y la app de usuarios aún no existe.

## Relacionado

- [probar-viajes-en-local.md](probar-viajes-en-local.md)
- [entorno-local.md](entorno-local.md)
