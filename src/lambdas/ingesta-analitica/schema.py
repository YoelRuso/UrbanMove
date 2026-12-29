"""Validador de las palabras de JSON Schema que usan los contratos de src/contracts/events.

Evita empaquetar una librería con binarios. Ante una palabra que no conoce falla, para que un
contrato que la empiece a usar no se dé por válido sin comprobarla.
"""

import re
import uuid
from datetime import datetime

ANNOTATIONS = {"$schema", "$id", "title", "description"}
TYPES = {
    "object": dict,
    "string": str,
    "integer": int,
    "number": (int, float),
    "null": type(None),
}


class Invalid(ValueError):
    pass


def validate(value, schema, load, path="$"):
    """Lanza ``Invalid`` si ``value`` no cumple ``schema``. ``load`` resuelve los ``$ref``."""
    for keyword, rule in schema.items():
        if keyword in ANNOTATIONS:
            continue
        if keyword == "$ref":
            validate(value, load(rule), load, path)
        elif keyword == "allOf":
            for part in rule:
                validate(value, part, load, path)
        elif keyword == "type":
            names = rule if isinstance(rule, list) else [rule]
            if isinstance(value, bool) or not any(
                isinstance(value, TYPES[name]) for name in names
            ):
                raise Invalid(f"{path} debe ser de tipo {rule}")
        elif keyword == "required":
            if isinstance(value, dict):
                missing = [name for name in rule if name not in value]
                if missing:
                    raise Invalid(f"{path} no tiene {', '.join(missing)}")
        elif keyword == "properties":
            if isinstance(value, dict):
                for name, sub in rule.items():
                    if name in value:
                        validate(value[name], sub, load, f"{path}.{name}")
        elif keyword == "const":
            if value != rule:
                raise Invalid(f"{path} debe ser {rule!r}")
        elif keyword == "enum":
            if value not in rule:
                raise Invalid(f"{path} debe ser uno de {rule}")
        elif keyword == "pattern":
            if isinstance(value, str) and not re.search(rule, value):
                raise Invalid(f"{path} no cumple el patrón {rule}")
        elif keyword == "minLength":
            if isinstance(value, str) and len(value) < rule:
                raise Invalid(f"{path} es demasiado corto")
        elif keyword in ("minimum", "maximum"):
            if isinstance(value, (int, float)):
                low = keyword == "minimum"
                if (value < rule) if low else (value > rule):
                    raise Invalid(f"{path} está fuera del límite {keyword} {rule}")
        elif keyword == "format":
            if isinstance(value, str):
                check_format(value, rule, path)
        else:
            raise Invalid(f"Palabra de JSON Schema no soportada: {keyword}")


def check_format(value, name, path):
    try:
        if name == "uuid":
            if str(uuid.UUID(value)) != value.lower():
                raise ValueError
        elif name == "date-time":
            if "T" not in value or datetime.fromisoformat(value).tzinfo is None:
                raise ValueError
        else:
            raise Invalid(f"Formato no soportado: {name}")
    except Invalid:
        raise
    except ValueError:
        raise Invalid(f"{path} no es un {name}") from None
