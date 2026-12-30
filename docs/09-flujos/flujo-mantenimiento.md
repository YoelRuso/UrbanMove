---
tipo: flujo
estado: borrador
responsable: Oussama
---

# Flujo 2: Mantenimiento (§11.2)

## Pasos (enunciado)

| # | Paso | Componente responsable (§4.1, §4.3) | Evento del catálogo relacionado |
|---|---|---|---|
| 1 | El sistema detecta un recurso con batería baja o avería. | [Batería y telemetría](../02-servicios/bateria-y-telemetria.md), [Incidencias](../02-servicios/incidencias.md), [Detección de mantenimiento](../04-lambdas/deteccion-de-mantenimiento.md) | `VehicleBatteryLow` |
| 2 | Se genera una orden de mantenimiento. | [Detección de mantenimiento](../04-lambdas/deteccion-de-mantenimiento.md), [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | — (no hay evento en el catálogo) |
| 3 | La app de mantenimiento retira el recurso. | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | `VehicleWithdrawnForMaintenance` |
| 4 | Se registra recarga o reparación. | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | — (no hay evento en el catálogo) |
| 5 | El recurso vuelve a estar disponible. | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | `VehicleReturnedToService` |
| 6 | El historial y los data marts reflejan el cambio. | [Historial](../02-servicios/historial.md), [data marts](../05-datos/data-marts.md) | — |

## Diagrama de secuencia requerido (§4.2)

Cubre el diagrama obligatorio de **retirada por mantenimiento**.

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuario
    actor M as Mantenimiento (app)
    participant I as Incidencias
    participant V as Viajes
    participant D as Lambda de detección
    participant O as Órdenes de mantenimiento
    participant A as Disponibilidad

    alt Avería
        U->>I: POST /incidents
        I--)D: IncidentReported
        D--)O: MaintenanceRequired (BREAKDOWN)
    else Batería baja o demasiados usos
        V--)D: RideFinished
        D->>D: Apunta el viaje y calcula minutos y usos (DynamoDB)
        D--)O: VehicleBatteryLow o MaintenanceRequired (EXCESSIVE_USE)
        D--)A: VehicleBatteryLow · LOW_BATTERY
    end
    O->>O: Abre la orden (OPEN), una activa por recurso
    M->>O: GET /maintenance-orders?status=OPEN
    opt No hace falta retirarlo
        M->>O: POST /{id}/cancel
        O--)A: MaintenanceOrderCancelled · AVAILABLE
        O--)D: MaintenanceOrderCancelled
    end
    M->>O: POST /{id}/withdraw
    O->>A: GET /availability/{resourceId}
    alt AVAILABLE o LOW_BATTERY
        A-->>O: 200
        O--)A: VehicleWithdrawnForMaintenance · WITHDRAWN
    else RESERVED, IN_USE u otro estado
        A-->>O: 200
        O-->>M: 409 RESOURCE_BUSY (la orden sigue OPEN)
    else Sin respuesta
        O-->>M: 503 AVAILABILITY_UNREACHABLE (la orden sigue OPEN)
    end
    M->>O: POST /{id}/tasks (RECHARGE, REPAIR o INSPECTION)
    O--)A: MaintenanceTaskStarted · CHARGING o REPAIRING
    M->>O: POST /{id}/tasks/{taskId}/finish
    O--)A: MaintenanceTaskFinished · READY_FOR_SERVICE
    O--)D: MaintenanceTaskFinished y VehicleReturnedToService
    M->>O: POST /{id}/return (zona)
    O--)A: VehicleReturnedToService · AVAILABLE
```

Las flechas discontinuas con punta abierta son eventos por SNS y SQS. Las que llegan a Disponibilidad son una
[propuesta](../10-equipo/propuesta-operaciones.md): ya se publican, pero Disponibilidad aún no las consume.

## Detalle técnico

- **Detecta** la [Lambda](../04-lambdas/deteccion-de-mantenimiento.md), **crea la orden**
  [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) y **valida el estado del recurso**
  [Disponibilidad](../02-servicios/disponibilidad.md).
- Cada cambio de la orden y su evento se guardan en la misma transacción (outbox): si SNS no responde, el evento
  sale después.
- Un evento repetido no abre dos órdenes, y dos personas no pueden retirar el mismo recurso a la vez.
- La consulta a Disponibilidad no bloquea el recurso: alguien puede reservarlo entre la respuesta y el evento. Está abierto
  en la [propuesta](../10-equipo/propuesta-operaciones.md).
- Si Mantenimiento está caído, los avisos esperan en `mantenimiento-deteccion-queue`.

## Guion de demostración

Con el entorno de [probar-operaciones-en-local.md](../07-devops/probar-operaciones-en-local.md):

1. **Avería:** reportar una en la app y ver aparecer la orden sola.
2. **Batería baja:** publicar un viaje de 85 minutos, que deja la batería estimada en el 15 %.
3. Retirar el recurso, registrar la tarea y devolverlo al servicio.

`demo_operaciones.py` hace los tres, intenta además retirar un vehículo en uso y comprueba cada paso.

> PENDIENTE: decidir qué data mart se enseña al final (paso 6).

## Relacionado

- [estados-recurso.md](../01-arquitectura/estados-recurso.md)
- [apps-cliente.md](../01-arquitectura/apps-cliente.md)
