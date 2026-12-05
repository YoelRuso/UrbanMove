"""Valida los contratos de src/contracts: lo ejecuta el pipeline en cada PR.

Comprueba que:
- cada JSON Schema de events/ es un esquema 2020-12 válido;
- cada ejemplo de events/examples/<Evento>.json cumple <Evento>.v1.json (con formatos uuid y date-time);
- cada evento tiene su ejemplo y cada ejemplo su esquema;
- cada api/*.openapi.yaml es un OpenAPI 3.1 válido y no repite claves (YAML se quedaría con la última).

Uso: python src/contracts/tools/validate_contracts.py
"""

import json
import sys
from pathlib import Path

import yaml
from jsonschema import Draft202012Validator, FormatChecker
from openapi_spec_validator import validate as validate_openapi
from referencing import Registry, Resource

CONTRACTS = Path(__file__).resolve().parent.parent
EVENTS = CONTRACTS / "events"
EXAMPLES = EVENTS / "examples"
APIS = CONTRACTS / "api"


class UniqueKeyLoader(yaml.SafeLoader):
    """Cargador de YAML que falla con claves repetidas en vez de quedarse con la última."""

    def construct_mapping(self, node, deep=False):
        seen = set()
        for key_node, _ in node.value:
            key = self.construct_object(key_node, deep=deep)
            if key in seen:
                raise yaml.constructor.ConstructorError(
                    None, None, f"clave repetida '{key}'", key_node.start_mark
                )
            seen.add(key)
        return super().construct_mapping(node, deep=deep)


def short(error):
    """Mensaje de un error sin volcar el documento entero."""
    return getattr(error, "message", None) or str(error).splitlines()[0]


def load_event_schemas():
    schemas = {}
    for path in sorted(EVENTS.glob("*.json")):
        schemas[path.name] = json.loads(path.read_text(encoding="utf-8"))
    return schemas


def check_events(errors):
    schemas = load_event_schemas()
    registry = Registry().with_resources(
        (schema["$id"], Resource.from_contents(schema)) for schema in schemas.values()
    )
    for name, schema in schemas.items():
        try:
            Draft202012Validator.check_schema(schema)
        except Exception as e:  # noqa: BLE001 - se informa de cualquier fallo del esquema
            errors.append(f"events/{name}: esquema no válido: {short(e)}")

    event_names = {
        name.removesuffix(".v1.json") for name in schemas if name != "envelope.v1.json"
    }
    example_names = {path.stem for path in EXAMPLES.glob("*.json")}
    for missing in sorted(event_names - example_names):
        errors.append(f"events/examples/{missing}.json: falta el ejemplo del evento")
    for orphan in sorted(example_names - event_names):
        errors.append(f"events/examples/{orphan}.json: no hay esquema {orphan}.v1.json")

    for event in sorted(event_names & example_names):
        validator = Draft202012Validator(
            schemas[f"{event}.v1.json"],
            registry=registry,
            format_checker=FormatChecker(),
        )
        example = json.loads((EXAMPLES / f"{event}.json").read_text(encoding="utf-8"))
        for error in validator.iter_errors(example):
            errors.append(
                f"events/examples/{event}.json: {error.json_path}: {error.message}"
            )
    return len(schemas), len(example_names)


def check_apis(errors):
    files = sorted(APIS.glob("*.openapi.yaml"))
    for path in files:
        try:
            validate_openapi(
                yaml.load(path.read_text(encoding="utf-8"), Loader=UniqueKeyLoader)
            )
        except Exception as e:  # noqa: BLE001
            errors.append(f"api/{path.name}: OpenAPI no válido: {short(e)}")
    return len(files)


def main():
    errors = []
    n_schemas, n_examples = check_events(errors)
    n_apis = check_apis(errors)
    if errors:
        print("\n".join(errors))
        print(f"\n{len(errors)} errores en los contratos.")
        return 1
    print(
        f"Contratos válidos: {n_schemas} esquemas de eventos, {n_examples} ejemplos y {n_apis} OpenAPI."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
