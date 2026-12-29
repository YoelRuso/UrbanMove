# UrbanMove

Backend distribuido para una empresa de **bicicletas y patinetes eléctricos** compartidos: los usuarios
reservan un vehículo, hacen un viaje y lo dejan en una zona permitida.

Es el proyecto final de Computación en la Nube (Grado en Ingeniería Informática, ULPGC, curso 2026-2027),
hecho por un grupo de tres personas. Practica microservicios, comunicación por eventos, funciones
Lambda y un Data Lake sobre AWS.

> **En desarrollo.** El flujo de reserva y viaje y los de mantenimiento y recolocación funcionan en local. Todavía no está desplegado en AWS.

## Cómo funciona

Cada servicio tiene su propia base de datos y avisa a los demás con eventos. Un tópico SNS reparte cada
evento a una cola SQS por consumidor, así que si uno se cae, sus mensajes le esperan.

```mermaid
flowchart LR
    U([Usuario]) --> R[Reservas]
    U --> V[Viajes]
    R -- consulta --> D[Disponibilidad]
    V -- consulta --> R
    R -- VehicleReserved --> B{{SNS + SQS}}
    V -- "RideStarted, RideFinished" --> B
    B --> D
    B -- RideStarted --> R
    B --> L[Lambda de ingesta] --> S[(Data Lake en S3)]
```

Por ejemplo, al reservar, Reservas comprueba que el vehículo está libre y publica `VehicleReserved`.
Disponibilidad lo recibe y marca el vehículo como reservado.

## Qué hay hecho

A 29 de diciembre de 2026:

| Parte | Hecho | Falta |
|---|---|---|
| Microservicios | Reservas, Viajes, Disponibilidad, Inventario, Identidad, Mantenimiento, Recolocación, Incidencias y Adquisiciones | Los demás, hasta 15 previstos. Que los cuatro primeros validen los tokens de Identidad y que Disponibilidad reaccione a mantenimiento y recolocación |
| Lambdas | Expiración de reservas, ingesta analítica, detección de mantenimiento y recolocación | Data marts |
| Datos | Data Lake con los eventos en bruto y validados | Capa agregada y data marts |
| Aplicaciones | Mantenimiento | Usuarios y dashboard |
| Infraestructura | Terraform sobre LocalStack y CI en cada pull request | Despliegue en AWS |

## Decisiones principales

- **[SNS con una cola SQS por consumidor](docs/08-adr/0002-bus-de-eventos-con-sns-y-sqs.md)** como bus de eventos.
- **[Una instancia de PostgreSQL con una base de datos por servicio](docs/08-adr/0003-una-instancia-rds-con-una-base-de-datos-por-servicio.md)**.
- **[Disponibilidad manda sobre el estado de cada vehículo](docs/08-adr/0005-disponibilidad-duena-del-estado-operativo.md)**.
- **Los eventos no se pierden si falla el bus:** se guardan en la misma transacción que el cambio y se
  publican después (*outbox*). Los consumidores descartan los repetidos.

El resto está en los [ADR](docs/08-adr/README.md).

## Tecnologías

Java 25 y Spring Boot 4.1 · Python 3.14 en las Lambdas · PostgreSQL · SNS, SQS, S3, DynamoDB y
EventBridge Scheduler · React · Terraform · Docker y LocalStack · GitHub Actions

## Probarlo en local

Necesitas Docker, Java 25, Python, Terraform y un token de [LocalStack](https://app.localstack.cloud).

```bash
cp .env.example .env      # y escribe en él tu LOCALSTACK_AUTH_TOKEN
docker compose up -d localstack
terraform -chdir=src/infra/local init
terraform -chdir=src/infra/local apply
```

Después, sigue [Probar el flujo de usuario en local](docs/07-devops/probar-flujo-usuario-en-local.md) para
arrancar los servicios y recorrer una reserva y un viaje completos. Para mantenimiento, recolocación e
incidencias, con su app, sigue [Probar operaciones en local](docs/07-devops/probar-operaciones-en-local.md).

Los tests de un servicio necesitan Docker, porque usan bases de datos reales con Testcontainers:

```bash
cd src/services/reservas
./mvnw verify
```

## Dónde está cada cosa

| Carpeta | Contenido |
|---|---|
| [`src/services`](src/services) | Un proyecto Spring Boot por microservicio |
| [`src/lambdas`](src/lambdas) | Las funciones Lambda |
| [`src/apps`](src/apps) | Las aplicaciones web |
| [`src/contracts`](src/contracts/README.md) | Los contratos de eventos (JSON Schema) y de API (OpenAPI) |
| [`src/infra`](src/infra) | Terraform |
| [`docs`](docs/README.md) | La documentación completa del proyecto |

## Equipo

| Persona | Se encarga de |
|---|---|
| Joel | Reservas, Viajes, Disponibilidad, Inventario y Zonas; Lambdas de expiración e ingesta; app de usuarios |
| Oussama | Identidad, Mantenimiento, Recolocación, Incidencias y Adquisiciones; Lambdas de detección y recolocación; app de mantenimiento |
| Sergio | Historial, Analítica, Perfiles, Telemetría y Notificaciones; Lambda de data marts; dashboard |

El detalle está en el [reparto de trabajo](docs/10-equipo/reparto.md).
