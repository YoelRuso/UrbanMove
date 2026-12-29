---
tipo: flujo
estado: borrador
responsable: Oussama
---

# Flujo 3: Analítica y recolocación (§11.3)

## Pasos (enunciado)

| # | Paso | Componente responsable | Evento del catálogo relacionado |
|---|---|---|---|
| 1 | Se simulan viajes o reservas en varias zonas. | [Reservas](../02-servicios/reservas.md), [Viajes](../02-servicios/viajes.md) | `VehicleReserved`, `RideStarted`, `RideFinished` |
| 2 | Los eventos se almacenan en el Data Lake. | [Ingesta analítica](../04-lambdas/ingesta-analitica.md), [Data Lake](../05-datos/data-lake.md) | — |
| 3 | Se actualiza al menos un data mart de demanda. | [Construcción de data marts](../04-lambdas/construccion-de-data-marts.md) | — |
| 4 | El sistema detecta déficit de recursos en una zona. | [Recolocación](../04-lambdas/recolocacion.md) (Lambda) | `DemandHotspotDetected` |
| 5 | Se crea una orden de recolocación. | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) | `RelocationOrderCreated` |
| 6 | La app de mantenimiento consulta y completa la orden. | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) | `RelocationOrderCompleted` |

## Diagrama de secuencia requerido (§4.2)

Cubre el diagrama obligatorio de **recolocación**.

```mermaid
sequenceDiagram
    autonumber
    participant B as Construcción de data marts
    participant S as Data Lake (S3)
    participant L as Lambda de recolocación
    participant R as Órdenes de recolocación
    actor M as Mantenimiento (app)
    participant A as Disponibilidad

    B->>S: Escribe curated/domain=demand/….json
    S--)L: ObjectCreated
    L->>S: Lee el data mart
    L->>L: Menos de 3 disponibles y más de 10 peticiones
    L--)R: DemandHotspotDetected (origen, tipo y cantidad)
    R->>R: Crea la orden (OPEN), una activa por zona y tipo
    R--)S: RelocationOrderCreated (por la ingesta)
    M->>R: GET /relocation-orders?status=OPEN
    M->>R: POST /{id}/assign
    M->>R: POST /{id}/start
    M->>R: POST /{id}/complete (recursos movidos)
    R--)S: RelocationOrderCompleted (por la ingesta)
    loop Por cada recurso movido
        R--)A: VehicleRelocated · nueva zona
    end
```

Falta el primer paso, que es de Sergio: mientras tanto el data mart se escribe a mano con un ejemplo. Que
Disponibilidad consuma `VehicleRelocated` es una [propuesta](../10-equipo/propuesta-operaciones.md).

## Detalle técnico

- El déficit lo detecta la [Lambda de recolocación](../04-lambdas/recolocacion.md) con la regla de §8.3; la orden
  la crea el servicio. Así la analítica no bloquea ni conoce la operación (§7.2).
- Recalcular el data mart de la misma ventana no repite órdenes: el `eventId` sale de la ventana, la zona y el tipo.

> PENDIENTE: decidir cómo se simulan los viajes y las reservas (script, generador de carga...).

## Guion de demostración

Con el ejemplo de `src/lambdas/recolocacion/dev/demanda_ejemplo.json`: el Centro ha tenido 14 peticiones de
bicicleta y le queda 1; a la Universidad le sobran (12). Al escribirlo se crea una orden para mover 4 bicicletas.
Pasos en [probar-operaciones-en-local.md](../07-devops/probar-operaciones-en-local.md).

## Relacionado

- [data-marts.md](../05-datos/data-marts.md)
- [requisitos-minimos.md](../00-proyecto/requisitos-minimos.md)
