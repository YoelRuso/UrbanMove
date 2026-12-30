---
tipo: devops
estado: borrador
responsable: Sergio
---

# Probar Batería y telemetría en local

Prueba a mano de [Batería y telemetría](../02-servicios/bateria-y-telemetria.md) con SNS y SQS en
LocalStack. Los demás servicios no se arrancan: sus eventos se publican a mano. Como aún no hay API,
el resultado se mira en los logs y en la base de datos.

## Requisitos

- Docker Desktop arrancado.
- JDK 25 y Terraform 1.16.
- Git Bash (con `python` disponible). Todos los comandos son de Git Bash.
- Cuenta de [LocalStack](https://app.localstack.cloud) con el Student Plan y su token (*Auth Token*).

La "instancia" `localhost.localstack.cloud:4566` que muestra la web de LocalStack no arranca nada: es
la dirección de tu propio equipo (igual que `localhost:4566`) y solo responde con el contenedor en
marcha.

## 1. Preparar (una vez)

Crea en la raíz del repositorio un fichero `.env` (está en `.gitignore`, nunca se sube):

```text
LOCALSTACK_AUTH_TOKEN=<tu token>
```

Sin él, `docker compose` falla con cualquier servicio, también con la base de datos.

## 2. Arrancar la infraestructura

Desde la raíz:

```bash
docker compose up -d localstack telemetria-db
curl http://localhost:4566/_localstack/health
```

`sns` y `sqs` deben aparecer como `available` o `running`. Si el contenedor se para, mira
`docker logs localstack`: lo habitual es un token mal copiado o sin licencia asignada.

```bash
terraform -chdir=src/infra/local init
terraform -chdir=src/infra/local apply
```

Responde `yes`. Crea todo lo que hay en local, no solo lo de telemetría. Si falla con
`QueueAlreadyExists`, ver [probar-flujo-usuario-en-local.md](probar-flujo-usuario-en-local.md).

```bash
docker exec localstack awslocal sqs list-queues
```

Deben salir `telemetria-{adquisiciones,viajes,mantenimiento,recolocacion}-queue` y sus `-dlq`.

## 3. Arrancar el servicio

En otra terminal. `JAVA_HOME` tiene que apuntar a un JDK 25:

```bash
export JAVA_HOME="/c/Users/<usuario>/.jdks/<jdk-25>"
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test
export SPRING_CLOUD_AWS_SQS_ENDPOINT=http://localhost:4566
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5434/telemetria
export SPRING_DATASOURCE_USERNAME=telemetria SPRING_DATASOURCE_PASSWORD=telemetria
cd src/services/telemetria
./mvnw spring-boot:run
```

Comprobación, desde la primera terminal (`{"status":"UP"...}`):

```bash
curl http://localhost:8090/actuator/health
```

## 4. Preparar las ayudas

En la primera terminal, desde la raíz:

```bash
uuid() { python -c 'import uuid; print(uuid.uuid4())' | tr -d '\r'; }
R1=$(uuid)

# El ejemplo del contrato para el recurso R1, con un eventId nuevo y la hora actual.
msg() {
  sed -e "s/f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f/$R1/" \
      -e "s/7b0f6f0e-3f2e-4a58-9d4a-0000000000[0-9]*/$(uuid)/" \
      -e "s/2026-12-02T09:15:30Z/$(date -u +%Y-%m-%dT%H:%M:%SZ)/" \
      "src/contracts/events/examples/$1.json"
}

publicar() {  # publicar <dominio> <mensaje>
  docker exec localstack awslocal sns publish \
    --topic-arn "arn:aws:sns:us-east-1:000000000000:urbanmove-$1-events" --message "$2" > /dev/null
}

ver() {
  docker exec telemetria-db psql -U telemetria -d telemetria -c \
    "SELECT battery_percent AS bateria, current_zone_id AS zona, accumulated_distance AS metros,
            uses_since_last_inspection AS usos FROM vehicle_telemetry WHERE resource_id = '$R1'"
}
```

## 5. Recorrer los casos

Ejecuta los comandos **de uno en uno**, esperando un par de segundos antes de `ver`. Las zonas de los
ejemplos empiezan por `1111` (A) y `2222` (B).

**Alta.**

```bash
publicar adquisiciones "$(msg VehiclePurchased)"
ver
```

**Viaje de 12 minutos**, y el mismo mensaje repetido:

```bash
VIAJE=$(msg RideFinished)
publicar viajes "$VIAJE"
ver
publicar viajes "$VIAJE"
ver
```

**Batería baja** (viaje de 68 minutos):

```bash
publicar viajes "$(msg RideFinished | sed 's/"durationSeconds": 720/"durationSeconds": 4080/')"
ver
```

**Recarga, revisión y recolocación:**

```bash
publicar mantenimiento "$(msg MaintenanceTaskFinished)"
ver
publicar mantenimiento "$(msg MaintenanceTaskFinished | sed 's/RECHARGE/INSPECTION/')"
ver
publicar recolocacion "$(msg VehicleRelocated)"
ver
```

**Un evento que no se consume:**

```bash
publicar viajes "$(msg RideStarted)"
```

| Caso | Batería | Zona | Metros | Usos | En el log |
|---|---|---|---|---|---|
| Alta | 100 | A | 0 | 0 | `Applied VehiclePurchased` |
| Viaje de 12 min | 88 | B | 2400 | 1 | `Applied RideFinished` |
| Repetido | 88 | B | 2400 | 1 | `Discarded duplicate RideFinished` |
| Viaje de 68 min | 20 | B | 16000 | 2 | `Applied` y el aviso `Event not published ... VehicleBatteryLow` |
| Recarga | 100 | B | 16000 | 2 | `Applied MaintenanceTaskFinished` |
| Revisión | 100 | B | 16000 | 0 | `Applied MaintenanceTaskFinished` |
| Recolocación | 100 | A | 16000 | 0 | `Applied VehicleRelocated` |
| `RideStarted` | sin cambios | | | | `Ignored RideStarted` |

## 6. Fallos y DLQ

Recarga de un recurso que no existe:

```bash
publicar mantenimiento "$(R1=$(uuid); msg MaintenanceTaskFinished)"
```

El log muestra `Failed MaintenanceTaskFinished` tres veces, separadas unos 30 segundos. Pasados unos
dos minutos, el mensaje está en la DLQ (`"ApproximateNumberOfMessages": "1"`):

```bash
DLQ=$(docker exec localstack awslocal sqs get-queue-url --queue-name telemetria-mantenimiento-dlq --query QueueUrl --output text | tr -d '\r')
docker exec localstack awslocal sqs get-queue-attributes --queue-url "$DLQ" --attribute-names ApproximateNumberOfMessages
```

**Servicio caído:** para el servicio (Ctrl+C), publica un viaje, arráncalo de nuevo y comprueba con
`ver` que se aplica.

## 7. Parar

Ctrl+C en el servicio y, desde la raíz:

```bash
docker compose stop localstack telemetria-db
```

Los datos se conservan para la próxima vez. `docker compose down -v` los borra, **incluidos los de las
bases de los otros servicios**.

## Qué no cubre

Que Viajes, Adquisiciones, Mantenimiento y Recolocación publiquen de verdad, la API (aún no existe) y
la publicación de `VehicleBatteryLow`.

## Relacionado

- [entorno-local.md](entorno-local.md)
- [probar-flujo-usuario-en-local.md](probar-flujo-usuario-en-local.md)
