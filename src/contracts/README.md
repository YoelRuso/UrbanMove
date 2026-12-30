# Contratos compartidos

Contratos de eventos y de APIs de UrbanMove, acordados por el grupo el 4 de diciembre de 2026. Son la
fuente que deben seguir los servicios y las Lambdas. La explicación de cada decisión está en el vault:

- Eventos: [docs/03-eventos/contratos-de-eventos.md](../../docs/03-eventos/contratos-de-eventos.md)
- APIs: [docs/02-servicios/apis-de-servicios.md](../../docs/02-servicios/apis-de-servicios.md)
- Normas comunes: [docs/06-estandares/estandares-transversales.md](../../docs/06-estandares/estandares-transversales.md)

Si un contrato cambia, se cambian en el mismo PR el fichero de aquí, el del vault y las fichas afectadas.

## Estructura

```text
src/contracts/
├── events/
│   ├── envelope.v1.json        # Sobre común: los siete campos de todo evento
│   ├── <Evento>.v1.json        # Un JSON Schema por evento (20)
│   └── examples/<Evento>.json  # Un evento de ejemplo válido por esquema
└── api/
    └── <servicio>.openapi.yaml # Un OpenAPI 3.1 por servicio
```

## Eventos

- JSON Schema 2020-12. Cada esquema de evento reutiliza `envelope.v1.json` con `$ref` y fija
  `eventType` y `schemaVersion`.
- Los `$id` usan el dominio reservado `urbanmove.example`: no se descargan de internet, el validador
  los resuelve entre los ficheros de esta carpeta.
- Los esquemas **no** prohíben campos extra: un consumidor ignora los campos que no conoce. Quitar o
  cambiar un campo obliga a crear `<Evento>.v2.json`.
- El campo `source` no se fija por evento.
- Siete eventos y los campos opcionales de `DemandHotspotDetected` y `RelocationOrderCompleted` son una propuesta
  por confirmar: [propuesta-operaciones.md](../../docs/10-equipo/propuesta-operaciones.md).

## APIs

Hay OpenAPI de Reservas, Viajes, Disponibilidad, Inventario, Zonas, Identidad, Adquisiciones, Mantenimiento,
Recolocación e Incidencias.
Los demás servicios añaden el suyo cuando lo diseñe su responsable. Cada fichero se lee solo, sin
referencias a otros, así que el formato de error (`Problem`) y la paginación se repiten en todos.

## Detalles que no estaban en el acuerdo

Al pasar las tablas a esquema hubo que concretar algunas cosas. Están marcadas para que las confirme
su responsable:

- `RideFinished.preliminaryCost` es un objeto `{amount, currency}`, igual que en la API de Viajes.
- El registro y el inicio de sesión de Identidad usan `email` y `password`, y registrar un correo
  repetido da 409. Confirmado por el responsable de Identidad.
- Los códigos `code` de los errores 400, 401, 403 y 404 no están fijados; solo los de negocio
  (`RESOURCE_UNAVAILABLE`, `INVALID_STATE`...).
- Las respuestas 201 llevan la cabecera `Location`, e iniciar un viaje puede dar 503 si Reservas o
  Disponibilidad no responden.

## Validación

[`tools/validate_contracts.py`](tools/validate_contracts.py) comprueba que los esquemas son válidos,
que cada ejemplo cumple su esquema, que cada evento tiene ejemplo y que cada OpenAPI es válido y no
repite claves. Lo ejecuta el job **Contratos** del pipeline en cada PR
([pipeline.md](../../docs/07-devops/pipeline.md)). En local:

```bash
python -m pip install -r src/contracts/tools/requirements.txt
python src/contracts/tools/validate_contracts.py
```

Además, cada servicio valida en sus tests sus respuestas y sus eventos contra estos ficheros.
