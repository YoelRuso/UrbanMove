---
tipo: lambda
estado: borrador
responsable: Oussama
---

# Lambda: Recolocación

**Obligatoria:** PENDIENTE (ver [README](README.md)).

Código en `src/lambdas/recolocacion/` y Terraform en `src/infra/local/lambda-recolocacion.tf`.

## Qué hace (§4.3)

Propone mover recursos desde zonas con exceso a zonas con déficit. La orden la crea
[Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) al recibir la propuesta.

## Disparador

Escribir un `.json` en `curated/domain=demand/` del bucket `urbanmove-datalake`. Así se ejecuta justo cuando hay
datos nuevos y quien construye el data mart no necesita conocerla. En el filtro de S3 el `=` se escribe `%3D`:
sin codificar no coincide nunca y la Lambda no se ejecuta, sin dar error.

## Entrada

El data mart de Demanda de una ventana temporal, completo en un solo fichero. **Este formato es una propuesta a
Sergio**, que es quien lo construye ([data-marts.md](../05-datos/data-marts.md)):

```json
{
  "windowStart": "2026-12-02T08:00:00Z",
  "windowEnd": "2026-12-02T09:00:00Z",
  "rows": [
    {"zoneId": "11112222-3333-4444-5555-666677778888", "resourceType": "BIKE", "demand": 14, "available": 1}
  ]
}
```

- `demand`: intentos de reserva y viajes iniciados en la zona durante la ventana.
- `available`: recursos disponibles en la zona al final de la ventana.
- **Un fichero nuevo por ventana**, sin sobrescribir: si se reescribe antes de que la Lambda lo lea, se pierde la
  ventana anterior.
- Una fila por zona y tipo, con todas las zonas: sin las que tienen exceso no hay de dónde mover.

Mientras no exista, se prueba con `src/lambdas/recolocacion/dev/demanda_ejemplo.json`.

## Regla

La de §8.3, por zona y tipo de recurso:

1. **Déficit:** menos de 3 disponibles y más de 10 peticiones en la ventana.
2. **Exceso:** más de 5 disponibles y sin tanta demanda.
3. Se atiende primero la zona con más demanda, y se traen recursos de la que más exceso tenga.
4. Se repone hasta 5 sin bajar de 5 en la zona de origen. Lo ya asignado no se ofrece a la siguiente.

Los umbrales son variables: `MIN_AVAILABLE` (3), `MIN_DEMAND` (10) y `TARGET_AVAILABLE` (5).

## Salida y efectos

Un `DemandHotspotDetected` por zona y tipo con déficit, en `urbanmove-demanda-events`, con `source`
`lambda-recolocacion`. Si hay de dónde traer recursos lleva `suggestedFromZoneId` y `suggestedQuantity`; si no,
el aviso sale igual, pero no se crea orden.

## Idempotencia y errores

- El `eventId` se calcula con el inicio y el fin de la ventana, la zona y el tipo: recalcular el data mart no repite órdenes.
- En ventanas seguidas, el servicio no abre otra orden mientras haya una activa para esa zona y tipo.
- Un data mart con otro formato se registra como `ERROR` y no se reintenta, porque no va a cambiar.
- Si S3 o SNS fallan, AWS reintenta dos veces y deja el aviso en `lambda-recolocacion-dlq`.

Decidido por Oussama, como responsable, el 29 de diciembre de 2026. Quién publica `DemandHotspotDetected` afecta
al grupo y está en la [propuesta](../10-equipo/propuesta-operaciones.md).

## Pruebas

```bash
cd src/lambdas/recolocacion
python -m pytest
```

## Relacionado

- [flujo-analitica-y-recolocacion.md](../09-flujos/flujo-analitica-y-recolocacion.md)
- [data-marts.md](../05-datos/data-marts.md)
