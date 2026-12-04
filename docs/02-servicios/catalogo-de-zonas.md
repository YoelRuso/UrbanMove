---
tipo: servicio
estado: borrador
responsable: Joel
---

# Catálogo de zonas

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| No | No |

## 1. Responsabilidad

Mantiene zonas permitidas, restricciones de aparcamiento, áreas de operación y metadatos
geográficos simplificados.

## 2. Qué NO hace

- No dice qué recursos hay ni cuáles están disponibles en una zona: eso es de
  [Disponibilidad](disponibilidad.md).
- No calcula déficit ni exceso por zona: eso es de la capa analítica
  ([data-marts.md](../05-datos/data-marts.md)).

## 3. Datos de los que es dueño

Zonas, restricciones de aparcamiento, áreas de operación y metadatos geográficos simplificados.

La API expone `id`, `name` y `parkingAllowed` ([apis-de-servicios.md](apis-de-servicios.md#zonas)).

> PENDIENTE: definir el nivel de simplificación geográfica.

## 4. API

Listar zonas y consultar una zona, para cualquier usuario autenticado. La zona permitida se valida
con `parkingAllowed`. Endpoints en [apis-de-servicios.md](apis-de-servicios.md#zonas).

## 5. Eventos que publica

Ninguno: el enunciado no le asocia eventos y el
[catálogo acordado](../03-eventos/contratos-de-eventos.md) tampoco.

## 6. Eventos que consume

Ninguno.

## 7. Dependencias de otros servicios

No depende de otros servicios. Lo consulta [Viajes](viajes.md) para validar la zona de destino al
finalizar un viaje.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

## 9. Decisiones y notas

- El usuario debe dejar el recurso "en una zona permitida" (§2).

> PENDIENTE: decidir si se implementa o si las zonas se gestionan como datos estáticos o semilla.

## 10. Relacionado

- [disponibilidad.md](disponibilidad.md)
- [viajes.md](viajes.md)
