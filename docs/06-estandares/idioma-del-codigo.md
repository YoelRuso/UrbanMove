---
tipo: estandar
estado: borrador
responsable: Joel
---

# Idioma del código y de la documentación

Regla propuesta por Joel el 17 de noviembre de 2026 al crear el esqueleto de
[Reservas](../02-servicios/reservas.md). Entra en vigor cuando se fusione el PR que la añade, con
la aprobación de otra persona del grupo ([git-y-pull-requests.md](git-y-pull-requests.md)).

## La regla

**El código va en inglés. La documentación va en español.**

| En inglés | En español |
|---|---|
| Paquetes, módulos, clases, interfaces, métodos, funciones, variables y constantes | Comentarios, Javadoc y docstrings |
| Nombres de los tests y de sus métodos | Este vault (`docs/`) y las fichas |
| Tablas, columnas, índices y ficheros de migración SQL | `README` de cada componente |
| Propiedades de configuración y variables de entorno | Descripciones de PR |
| Recursos y variables de Terraform | Marcas `> PENDIENTE: ...` en el código |
| Mensajes de log y de excepción | |
| Rutas y campos de las API y de los eventos | |

- Los nombres de eventos y estados ya van en inglés, tal como aparecen en el enunciado (§5, §6; ver
  la regla 6 de [docs/README.md](../README.md)).
- Los términos del dominio se traducen de forma estable: reserva → `reservation`, recurso →
  `resource`, usuario → `user`, viaje → `ride`. Si un término no tiene traducción clara, se elige
  una y se usa siempre la misma.
- Los nombres de carpeta de `src/` siguen la estructura de
  [git-y-pull-requests.md](git-y-pull-requests.md) y no se renombran por esta regla
  (por ejemplo, `src/services/reservas`).
- Los diagramas de [01-arquitectura/diagramas](../01-arquitectura/diagramas/) usan nombres en
  español. Describen la estructura, pero no fijan los nombres del código.

## Fuera de esta regla

- Los textos que ve el usuario en las apps.
- El idioma de los mensajes de commit, que depende de la convención de commits aún pendiente
  ([git-y-pull-requests.md](git-y-pull-requests.md)).

## Relacionado

- [api.md](api.md)
- [eventos.md](eventos.md)
- [tests.md](tests.md)
