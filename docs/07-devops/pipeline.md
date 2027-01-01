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

Acordado por el grupo el 4 de diciembre de 2026, a partir de la propuesta de Joel.

Fichero [`.github/workflows/ci.yml`](../../.github/workflows/ci.yml). Se ejecuta en cada PR hacia
`develop` o `main` y en cada push a esas ramas. Todos los jobs corren en paralelo:

| Job | Qué comprueba | Falla si |
|---|---|---|
| Detectar servicios, Lambdas y apps | Busca `src/services/<servicio>/pom.xml`, `src/lambdas/<lambda>/` con `requirements.txt` o `pyproject.toml` y `src/apps/<app>/package-lock.json` | Nunca: solo prepara la lista |
| Servicio `<servicio>` | `./mvnw verify` (tests unitarios, de integración con Testcontainers y de contrato), PMD con sus reglas por defecto, hadolint y `docker build` si hay `Dockerfile` | Falla un test, PMD encuentra un problema o la imagen no se construye |
| Lambda `<lambda>` | `ruff check`, `ruff format --check` y `pytest` si hay carpeta `tests/` | Falla el lint, el formato o un test |
| App `<app>` | `npm ci` y los scripts `lint`, `test` y `build` | Falla cualquiera de ellos |
| Contratos | [`validate_contracts.py`](../../src/contracts/tools/validate_contracts.py): esquemas 2020-12 válidos, cada ejemplo cumple su esquema, cada evento tiene ejemplo y cada OpenAPI es válido y sin claves repetidas | Algún contrato no es válido |
| Lint del repositorio | actionlint en los workflows y ruff en el resto del Python | Un workflow o un script no pasa |
| Terraform | `fmt -check` y `validate` de cada carpeta de `src/infra/`, sin backend ni credenciales | Formato o configuración no válidos |
| Secretos (gitleaks) | Todo el historial de git, con los valores ocultos en el log | Encuentra un posible secreto |
| CI completo | Resume los anteriores en un solo check | Alguno ha fallado |

**Añadir un servicio, una Lambda o una app no requiere tocar el workflow.** Basta con que el proyecto esté en
su carpeta: un servicio con `pom.xml` y `mvnw` (con permiso de ejecución), una Lambda con
`requirements.txt` o `pyproject.toml` y sus tests en `tests/`, y una app con `package-lock.json`. El nombre de la carpeta debe ir en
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

Acordadas por el grupo el 4 de diciembre de 2026:

- **Plataforma:** GitHub Actions.
- **Disparadores:** PR y push hacia `develop` y `main`, y a mano (`workflow_dispatch`). Las
  etiquetas se usarán para el despliegue, cuando exista.
- **Qué se prueba:** todos los servicios y Lambdas en cada cambio, en paralelo. Con pocos servicios
  es rápido y detecta roturas entre ellos. Se filtrará por carpeta si el pipeline pasa de unos 10
  minutos.
- **Lint y análisis estático:**
  - PMD con sus reglas por defecto para Java, que no obliga a reformatear el código existente.
  - ruff para Python, hadolint para los Dockerfile y actionlint para los workflows.
  - `terraform fmt` y `validate` para Terraform, y gitleaks para los secretos.
  - CodeQL no se incluye, porque en un repositorio privado necesita GitHub Advanced Security.
- **Secretos:** el CI no usa ninguno. Cuando haga falta (el token de LocalStack o el despliegue a
  AWS), se guardará como secreto de un *environment* de GitHub con aprobación manual. Para AWS se
  usará OIDC en lugar de claves de larga duración.
- **Despliegue:** no se despliega hasta que exista la infraestructura de AWS. Después será manual
  (`workflow_dispatch`) y con aprobación, para no dejar recursos encendidos (§17).

Las pruebas de integración con LocalStack en el CI siguen pendientes en
[tests.md](../06-estandares/tests.md) ([ADR 0001](../08-adr/0001-emulacion-local-de-aws-con-localstack.md)).

> PENDIENTE: elegir el registro de imágenes (ECR es una ampliación valorable, §15).

## Siguientes pasos

No están en este PR porque dependen de decisiones o de código que aún no existe:

- Publicar las imágenes en un registro (ECR o GHCR) y desplegar: depende del registro y de la cuenta
  de AWS ([despliegue.md](despliegue.md)).
- Empaquetar las Lambdas en el CI. Hoy las empaqueta Terraform al aplicar (`archive_file`), no el
  workflow.
- Pruebas de integración contra LocalStack en el CI: necesitan un token de LocalStack como secreto.
- Proteger `develop` y `main` exigiendo el check **CI completo**. Hoy ninguna de las dos está
  protegida en GitHub ([git-y-pull-requests.md](../06-estandares/git-y-pull-requests.md)).

## Relacionado

- [tests.md](../06-estandares/tests.md)
- [despliegue.md](despliegue.md)
- [11-evidencias/README.md](../11-evidencias/README.md)
