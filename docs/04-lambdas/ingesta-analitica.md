---
tipo: lambda
estado: borrador
responsable: Joel
---

# Lambda: Ingesta analítica

**Obligatoria:** PENDIENTE (ver [README](README.md)).

## Qué hace (§4.3)

Copia o transforma eventos hacia el Data Lake y actualiza particiones o metadatos.

## Disparador

Una cola `ingesta-<dominio>-queue` por tópico, que invoca la función en lotes de hasta 10
([ADR 0006](../08-adr/0006-ingesta-y-data-lake-en-s3.md)). Hoy: Adquisiciones, Reservas y Viajes.

## Entrada

Todos los eventos de dominio del [catálogo](../03-eventos/README.md), con el sobre en bruto.

## Salida y efectos

| Prefijo | Qué se escribe |
|---|---|
| `raw/` | El mensaje tal como llega, siempre |
| `trusted/` | El evento, si cumple su JSON Schema de `src/contracts/events/` |
| `rejected/` | El mensaje y el motivo, si no lo cumple |

Rutas en [data-lake.md](../05-datos/data-lake.md). La capa `curated` no la escribe esta función.

> PENDIENTE: decidir qué componente genera la capa curated (afecta a los data marts).

> PENDIENTE: decidir el catálogo de metadatos, si se usa alguno (p. ej. Glue).

## Idempotencia y errores

- El nombre del objeto es el `eventId`: una entrega repetida sobrescribe el mismo objeto.
- Un evento inválido va a `rejected/` y no se reintenta, porque no va a cambiar.
- Si falla la escritura en S3, solo ese mensaje vuelve a la cola; tras tres intentos va a la DLQ.

## Implementación

`src/lambdas/ingesta-analitica/` y `src/infra/local/datalake.tf`. Terraform empaqueta los contratos
con la función. `schema.py` valida solo las palabras de JSON Schema que usan los contratos y rechaza
el evento si aparece otra.

Comprobado en LocalStack el 8 de diciembre de 2026 publicando en los tres tópicos: los eventos
válidos quedaron en `raw/` y `trusted/`, y uno sin `payload` en `raw/` y `rejected/`. Sin probar la
DLQ ni AWS. Para ver el contenido:

```bash
docker exec localstack awslocal s3 ls s3://urbanmove-datalake --recursive
```

## Notas

- Pregunta de defensa: "¿Cómo llega un evento al Data Lake?" (§18).
- Debe poder procesar eventos en paralelo (§7.2).

## Relacionado

- [data-lake.md](../05-datos/data-lake.md)
- [construccion-de-data-marts.md](construccion-de-data-marts.md)
