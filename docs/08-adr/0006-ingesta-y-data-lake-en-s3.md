---
tipo: adr
estado: borrador
responsable: Joel
---

# ADR 0006: Ingesta por colas hacia un Data Lake en S3

- **Estado:** aceptado
- **Fecha:** 2026-12-08
- **Autores:** Joel

## Problema

Los eventos de dominio tienen que llegar a un Data Lake separado de los microservicios, con capas y
particionado (§8.1), sin frenar la reserva ni el viaje (§7.2).

## Alternativas

1. **Lambda suscrita directamente a SNS**: menos piezas, pero sin lotes ni control de reintentos.
2. **Una cola SQS por tópico que invoca la Lambda por lotes**: reintentos y DLQ como el resto de
   consumidores, a cambio de más recursos.
3. **Capas promovidas por funciones separadas**: separa mejor las responsabilidades, pero es más
   trabajo.

Para el almacenamiento se consideraron S3, MinIO y ficheros; para el formato, JSON y Parquet.

## Decisión

Alternativa 2, con S3 (LocalStack en local). Una sola Lambda escribe `raw` y `trusted` en JSON.

## Consecuencias

- Positivas: la ingesta es asíncrona y no afecta a los servicios; no hay dependencias que empaquetar.
- Negativas o riesgos: JSON es peor que Parquet para consultar. La capa `curated` no existe todavía.
- Ficheros del vault afectados: [data-lake.md](../05-datos/data-lake.md) e
  [ingesta-analitica.md](../04-lambdas/ingesta-analitica.md).
