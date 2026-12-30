---
tipo: devops
estado: borrador
responsable: Oussama
---

# Probar operaciones en local

Cómo levantar Identidad, Adquisiciones, Mantenimiento, Recolocación e Incidencias con sus Lambdas en LocalStack, y
recorrer los flujos de [mantenimiento](../09-flujos/flujo-mantenimiento.md) y
[recolocación](../09-flujos/flujo-analitica-y-recolocacion.md).

## Qué se usa

| Pieza | Puerto |
|---|---|
| LocalStack (SNS, SQS, S3, DynamoDB y Lambdas) | 4566 |
| PostgreSQL, con una base de datos por servicio | 5440 |
| Disponibilidad | 8082 |
| Inventario | 8085 |
| Identidad | 8086 |
| Adquisiciones | 8087 |
| Mantenimiento | 8088 |
| Recolocación | 8089 |
| Incidencias | 8090 |
| App de mantenimiento | 5174 |

## Arrancar

Necesita [#44](https://github.com/YoelRuso/UrbanMove/pull/44): sin él, Disponibilidad e Inventario rechazan los tokens
de Identidad y no se puede retirar ningún recurso.

Desde la raíz, con el `.env` de [entorno-local.md](entorno-local.md). El orden importa: los servicios necesitan
que sus colas existan.

```bash
docker compose up -d localstack
terraform -chdir=src/infra/local init
terraform -chdir=src/infra/local apply
docker compose --profile operaciones up -d --build
```

Sin Terraform instalado, sirve su imagen de Docker (en Git Bash):

```bash
MSYS_NO_PATHCONV=1 docker run --rm -it --network urbanmove -v "$(pwd -W)/src:/src" -w /src/infra/local \
  --entrypoint sh hashicorp/terraform:1.16.6 \
  -c "terraform init && terraform apply -var localstack_endpoint=http://localstack:4566"
```

## Comprobar los flujos

```bash
python src/infra/local/demo_operaciones.py
```

Crea sus propios usuarios y recursos, así que se puede repetir. Comprueba permisos, compra idempotente, alta en
Inventario y Disponibilidad, una avería y una batería baja hasta la vuelta al servicio, que un vehículo en uso no se
puede retirar, y una recolocación por demanda. En cada paso comprueba el estado y la zona en Disponibilidad. Los
viajes se simulan publicando sus eventos.

## Usar la app

```bash
cd src/apps/mantenimiento
npm ci
npm run dev
```

En http://localhost:5174 se entra con el administrador local de `docker-compose.yml`. Para tener un usuario de
mantenimiento, hay que registrarlo y darle el rol con `PUT /api/v1/users/{userId}/roles`.

Para que aparezca una orden de recolocación sin el script:

```bash
docker cp src/lambdas/recolocacion/dev/demanda_ejemplo.json localstack:/tmp/d.json
docker exec localstack awslocal s3 cp /tmp/d.json "s3://urbanmove-datalake/curated/domain=demand/d.json"
```

Solo crea la orden la primera vez: con la misma ventana, el aviso repetido se descarta.

## Simular una caída

Comprobado el 29 de diciembre de 2026: una avería reportada con Mantenimiento caído no se pierde.

1. Parar el servicio: `docker compose --profile operaciones stop mantenimiento`.
2. Reportar una avería en la app. Se guarda, y el aviso espera en `mantenimiento-deteccion-queue`.
3. Arrancarlo: `docker compose --profile operaciones start mantenimiento`. La orden aparece sola en unos 20 s.

Mientras tanto, la app muestra el error y su correlación solo en Mantenimiento; las demás secciones funcionan.

## Si algo falla

- **La Lambda de expiración registra errores cada minuto:** es normal si Reservas no está levantado.
- **401 tras reiniciar Identidad:** sin `IDENTIDAD_JWT_PRIVATE_KEY` genera otra clave y los tokens anteriores
  dejan de valer. Hay que volver a entrar.
- **Disponibilidad no encuentra su base de datos:** el volumen es anterior a ella. Se crea con las tres últimas líneas de
  `src/infra/local/operaciones-db.sql` en `docker exec -it operaciones-db psql -U postgres`.
- **503 al retirar:** Disponibilidad no responde o rechaza el token. La orden sigue abierta.
- **Seguir un caso:** `docker compose --profile operaciones logs | grep <correlationId>`. Cada servicio registra los
  eventos que publica y los que consume con la correlación de la petición que los originó.

## Parar

```bash
docker compose --profile operaciones down
```

Con `-v` se borran también los datos, incluidos los de las demás bases de datos y los de LocalStack.

## Relacionado

- [entorno-local.md](entorno-local.md)
- [propuesta-operaciones.md](../10-equipo/propuesta-operaciones.md)
