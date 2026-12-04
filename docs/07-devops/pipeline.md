---
tipo: devops
estado: borrador
responsable: PENDIENTE
---

# Pipeline CI/CD (§10)

El repositorio debe incluir una práctica DevOps visible y reproducible. No basta con tener
código que funcione manualmente: hay que demostrar cómo se construye, prueba y despliega el
sistema.

## Mínimos del pipeline (§10)

- [x] Ejecutar pruebas automáticas de varios microservicios en cada cambio. El pipeline prueba
      cualquier servicio de `src/services/`; de momento solo existe Reservas.
- [x] Construir imágenes Docker para los microservicios desplegables o, al menos, para los
      servicios críticos. Se construye la de cada servicio que tenga `Dockerfile` (hoy, Reservas).
- [x] Validar formato, estilo o análisis estático de código.
- [ ] Empaquetar o desplegar Lambdas mediante comandos versionados. Las Lambdas ya se prueban;
      falta empaquetarlas cuando existan.
- [ ] Ejecutar migraciones, semillas de datos o preparación de infraestructura de forma
      documentada. Las migraciones de Flyway se ejecutan en los tests y Terraform se valida; faltan
      las semillas.
- [x] Publicar artefactos, logs de pipeline, capturas o evidencias de ejecución. Los informes de
      tests y de PMD se guardan 14 días como artefactos de cada ejecución.
- [x] Evitar imprimir credenciales o secretos en los logs. El CI no usa secretos y gitleaks oculta
      lo que encuentre.

Entregable: evidencia de CI/CD funcionando, con ejecución de pruebas, construcción de imágenes
o artefactos y validaciones automáticas (§13.11).

## Qué hace el pipeline

> Propuesta de Joel en el PR `feat/pipeline-ci`. Es una propuesta y no un acuerdo: queda aceptada
> cuando el grupo apruebe el PR.

Fichero [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml). Se ejecuta en cada PR hacia
`develop` o `main` y en cada push a esas ramas. Todos los jobs corren en paralelo:

| Job | Qué comprueba | Falla si |
|---|---|---|
| Detectar servicios y Lambdas | Busca `src/services/<servicio>/pom.xml` y `src/lambdas/<lambda>/` con `requirements.txt` o `pyproject.toml` | Nunca: solo prepara la lista |
| Servicio `<servicio>` | `./mvnw verify` (tests unitarios, de integración con Testcontainers y de contrato), PMD con sus reglas por defecto, hadolint y `docker build` si hay `Dockerfile` | Falla un test, PMD encuentra un problema o la imagen no se construye |
| Lambda `<lambda>` | `ruff check`, `ruff format --check` y `pytest` si hay carpeta `tests/` | Falla el lint, el formato o un test |
| Contratos | [`validate_contracts.py`](../../src/contracts/tools/validate_contracts.py): esquemas 2020-12 válidos, cada ejemplo cumple su esquema, cada evento tiene ejemplo y cada OpenAPI es válido y sin claves repetidas | Algún contrato no es válido |
| Lint del repositorio | actionlint en los workflows y ruff en el resto del Python | Un workflow o un script no pasa |
| Terraform | `fmt -check` y `validate` de cada carpeta de `src/infra/`, sin backend ni credenciales | Formato o configuración no válidos |
| Secretos (gitleaks) | Todo el historial de git, con los valores ocultos en el log | Encuentra un posible secreto |
| CI completo | Resume los anteriores en un solo check | Alguno ha fallado |

**Añadir un servicio o una Lambda no requiere tocar el workflow.** Basta con que el proyecto esté en
su carpeta: un servicio con `pom.xml` y `mvnw` (con permiso de ejecución), y una Lambda con
`requirements.txt` o `pyproject.toml` y sus tests en `tests/`. El nombre de la carpeta debe ir en
minúsculas, con cifras y guiones. Antes de abrir el PR conviene ejecutar en local lo mismo que el
pipeline: `./mvnw verify pmd:check` en un servicio, o `ruff check .`, `ruff format --check .` y
`pytest` en una Lambda.

Seguridad del propio pipeline:

- Permisos de solo lectura (`contents: read`) y ningún secreto.
- Las actions van fijadas por SHA y las imágenes de herramientas por digest, para que no cambien sin un PR.
- Dependabot ([`.github/dependabot.yml`](../../.github/dependabot.yml)) propone cada lunes PR hacia
  `develop` con las actualizaciones de Maven, Docker, actions, pip y Terraform. Esos PR pasan el
  mismo CI.

La imagen de Reservas ([`Dockerfile`](../../src/services/reservas/Dockerfile)) se construye en dos
etapas, lleva solo el JRE y corre con un usuario sin privilegios (UID 10001).

## Decisiones

La plataforma de CI/CD es **GitHub Actions**. Se propone que las pruebas de integración usen LocalStack
con un token de CI guardado como secreto del repositorio, pendiente en
[tests.md](../06-estandares/tests.md)
([ADR 0001](../08-adr/0001-emulacion-local-de-aws-con-localstack.md)).

> PENDIENTE: definir las etapas y disparadores (push, PR, rama principal, etiquetas).
>
> Propuesta: PR y push hacia `develop` y `main`, y a mano (`workflow_dispatch`). Las etiquetas,
> para el despliegue, cuando exista.

> PENDIENTE: decidir si el pipeline solo construye los servicios que cambian o todos.
>
> Propuesta: todos, en paralelo. Con pocos servicios es rápido y detecta roturas entre servicios.
> Se puede filtrar por carpeta si el pipeline pasa de unos 10 minutos.

> PENDIENTE: elegir el registro de imágenes (ECR es una ampliación valorable, §15).

> PENDIENTE: elegir las herramientas de lint y análisis estático.
>
> Propuesta: PMD con sus reglas por defecto para Java (no obliga a reformatear el código existente),
> ruff para Python, hadolint para los Dockerfile, actionlint para los workflows, `terraform fmt` y
> `validate`, y gitleaks para los secretos. CodeQL no se incluye: en un repositorio privado
> necesita GitHub Advanced Security.

> PENDIENTE: definir la gestión de secretos en el pipeline.
>
> Propuesta: el CI no usa ningún secreto. Cuando haga falta (token de LocalStack, despliegue a AWS),
> se guarda como secreto de un *environment* de GitHub con aprobación manual, y para AWS se usa
> OIDC en vez de claves de larga duración.

> PENDIENTE: decidir si el pipeline despliega automáticamente y a qué entorno.
>
> Propuesta: no hasta que exista la infraestructura de AWS. Después, despliegue manual
> (`workflow_dispatch`) con aprobación, para no dejar recursos encendidos (§17).

## Siguientes pasos

No están en este PR porque dependen de decisiones o de código que aún no existe:

- Publicar las imágenes en un registro (ECR o GHCR) y desplegar: depende del registro y de la cuenta
  de AWS ([despliegue.md](despliegue.md)).
- Empaquetar las Lambdas con un comando versionado, cuando exista la primera.
- Pruebas de integración contra LocalStack en el CI: necesitan un token de LocalStack como secreto.
- Proteger `develop` y `main` exigiendo el check **CI completo**. Hoy ninguna de las dos está
  protegida en GitHub ([git-y-pull-requests.md](../06-estandares/git-y-pull-requests.md)).

## Relacionado

- [tests.md](../06-estandares/tests.md)
- [despliegue.md](despliegue.md)
- [11-evidencias/README.md](../11-evidencias/README.md)
