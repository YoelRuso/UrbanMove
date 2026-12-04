---
tipo: adr
estado: revisado
responsable: Joel
---

# ADR 0005: Disponibilidad, dueña del estado operativo del recurso

- **Estado:** aceptado (4 de diciembre de 2026)
- **Fecha:** 2026-12-04
- **Autores:** Joel

## Problema

El enunciado reparte la información de un recurso entre Inventario, Disponibilidad y Mantenimiento
sin decir quién manda sobre su estado (`AVAILABLE`, `RESERVED`, `IN_USE`...). Si dos servicios lo
escriben, se contradicen; si nadie lo valida, se permiten transiciones imposibles.

## Alternativas

1. **Inventario, dueño de todo el estado**.
   - Ventajas: una sola fuente.
   - Inconvenientes: Inventario entra en el camino caliente de reservas y viajes, y mezcla el estado
     administrativo con el operativo.
2. **Disponibilidad, dueña del estado operativo; Inventario, del activo y su estado administrativo**.
   - Ventajas: separa lo que el enunciado separa. Disponibilidad ya decide qué es reservable.
   - Inconvenientes: Disponibilidad depende de recibir bien los eventos.
3. **Sin dueño único, estado derivado por cada servicio**.
   - Ventajas: cada servicio manda sobre lo suyo.
   - Inconvenientes: es lo más difícil de explicar en la defensa.

## Decisión

La alternativa 2. Disponibilidad mantiene el estado operativo a partir de los eventos y valida las
transiciones; no tiene API de escritura. Inventario guarda el activo y su estado administrativo
(`ACTIVE` en la versión 1). Motivo principal: cada servicio tiene un solo motivo para cambiar y la
regla se explica en una frase.

La doble reserva no depende de esta decisión: la impide una restricción única parcial en la base de
Reservas, y Disponibilidad es una proyección con consistencia eventual.

## Consecuencias

- Positivas: Reservas y Viajes solo leen de Disponibilidad. Inventario queda fuera del camino caliente.
- Negativas o riesgos: si se pierden o se retrasan eventos, Disponibilidad muestra un estado viejo
  durante un tiempo. Lo mitigan la DLQ, la idempotencia y el outbox del
  [ADR 0002](0002-bus-de-eventos-con-sns-y-sqs.md).
- Ficheros del vault afectados:
  - [estado-y-reservas.md](../01-arquitectura/estado-y-reservas.md)
  - [estados-recurso.md](../01-arquitectura/estados-recurso.md)
  - [propiedad-de-datos.md](../01-arquitectura/propiedad-de-datos.md)
  - [disponibilidad.md](../02-servicios/disponibilidad.md)
  - [inventario-de-recursos.md](../02-servicios/inventario-de-recursos.md)
