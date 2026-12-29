---
tipo: estandar
estado: borrador
responsable: Joel
---

# Commits

Cómo se parte el trabajo en commits dentro de una rama `feat/*` o `fix/*`. El modelo de ramas y
los pull requests están en [git-y-pull-requests.md](git-y-pull-requests.md).

## Tamaño

- **Un commit por cambio coherente**, que se pueda resumir en una frase y revertir sin romper otra
  cosa. Ni un commit por fichero ni uno con toda la tarea mezclada.
- Se separan los temas distintos aunque se hayan hecho a la vez. Por ejemplo: una norma del vault,
  el ajuste de los agentes y el código de un servicio van en commits separados.
- Un cambio de comportamiento va en el mismo commit que su ficha y sus pruebas.
- Cada commit deja el repositorio compilando y con las pruebas de lo tocado en verde.

## Mensaje

- Asunto en español, en infinitivo y sin punto final, de unos 72 caracteres como máximo.
- Prefijo según la propuesta de Conventional Commits de
  [git-y-pull-requests.md](git-y-pull-requests.md) (`feat`, `fix`, `docs`, `test`, `refactor`,
  `chore`, `ci`), con ámbito opcional: `feat(reservas): crear el esqueleto hexagonal`.
- Cuerpo opcional, separado por una línea en blanco: explica el porqué y lo que queda pendiente,
  no repite el diff.
- Sin `Co-authored-by` ni menciones a Claude o a agentes de IA.

## Qué no entra

- Ficheros ajenos al cambio, artefactos de compilación (`target/`, `node_modules/`, `dist/`) ni
  ficheros personales.
- Credenciales, tokens ni `.env` (§17).

## Rama

- Nunca se hace commit directo en `main` ni en `develop`.
- Si la rama actual pertenece a otra tarea, se crea una `feat/*` o `fix/*` nueva para el cambio.

## Agentes de IA

- Hacen commit **sin preguntar** al terminar cada cambio coherente, siguiendo esta norma, y dicen
  qué commits han creado.
- Push, pull request y fusión, solo si se les pide.
