---
tipo: datos
estado: borrador
responsable: Joel
---

# Data Lake de eventos (§8, §8.1)

El proyecto incluye una capa analítica separada de los microservicios operacionales. Los
microservicios **no** usan el Data Lake como base de datos transaccional. El Data Lake recoge
eventos para análisis, auditoría y generación de data marts.

Puede implementarse con S3, LocalStack, MinIO, ficheros particionados o una alternativa
justificada.

S3, en el bucket `urbanmove-datalake` ([ADR 0006](../08-adr/0006-ingesta-y-data-lake-en-s3.md)).

## Capas

| Capa | Contenido (§8.1) | Quién escribe | Formato |
|---|---|---|---|
| Raw | Eventos tal como llegan desde los microservicios o el bus de eventos. | Ingesta analítica | JSON |
| Trusted | Eventos validados, normalizados y con esquema conocido. | Ingesta analítica | JSON |
| Curated | Datos preparados para consumo analítico y construcción de data marts. | PENDIENTE | PENDIENTE |

El mínimo para aprobar exige separación "raw, trusted o curated, aunque sea simplificada" (§14).

> PENDIENTE: decidir quién genera la capa curated y en qué formato.

## Particionado

Se recomienda particionar por **fecha, tipo de evento y microservicio productor**. Ejemplos
del enunciado:

```
s3://urbanmove-datalake/raw/year=2026/month=09/day=10/source=rides/
s3://urbanmove-datalake/trusted/event_type=RideFinished/
s3://urbanmove-datalake/curated/domain=demand/
```

El Data Lake debe almacenar eventos particionados para crecer por volumen y tiempo (§7.2).

`raw/`, `trusted/` y `rejected/` usan la misma ruta, con la fecha de `occurredAt` en UTC:

```
<capa>/year=2026/month=12/day=02/source=viajes/event_type=RideStarted/<eventId>.json
```

Un mensaje sin esos campos válidos va a `<capa>/unparsed/<messageId>.json`.

## Requisitos relacionados

- La ingesta la hace la Lambda [Ingesta analítica](../04-lambdas/ingesta-analitica.md).
- El flujo de analítica pide que "los eventos se almacenen en el Data Lake" (§11.3).
- El flujo de usuario termina con "Se genera historial y eventos para el Data Lake" (§11.1).

> PENDIENTE: decidir la retención de datos y el tratamiento de datos personales en el Data Lake.

## Relacionado

- [data-marts.md](data-marts.md)
- [03-eventos/README.md](../03-eventos/README.md)
- [infraestructura.md](../07-devops/infraestructura.md)
