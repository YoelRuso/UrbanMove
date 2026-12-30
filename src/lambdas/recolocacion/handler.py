"""Lambda de recolocación: propone mover recursos de las zonas con exceso a las que tienen déficit.

Se ejecuta cuando se escribe el data mart de demanda en ``curated/domain=demand/``. Publica un
``DemandHotspotDetected`` por zona y tipo con déficit; la orden la crea el servicio de Recolocación.
Ficha: docs/04-lambdas/recolocacion.md.
"""

import json
import os
import uuid
from datetime import UTC, datetime
from functools import cache
from urllib.parse import unquote_plus

SERVICE = "lambda-recolocacion"
# Con la misma ventana, zona y tipo sale siempre el mismo eventId: recalcular el data mart no repite avisos.
NAMESPACE = uuid.uuid5(uuid.NAMESPACE_URL, "https://urbanmove.example/recolocacion")
RESOURCE_TYPES = {"BIKE", "SCOOTER"}


@cache
def s3():
    import boto3  # lo trae el runtime; los tests sustituyen esta función

    return boto3.client("s3")


@cache
def sns():
    import boto3

    return boto3.client("sns")


def log(level, message, **fields):
    entry = {
        "timestamp": datetime.now(UTC).isoformat(),
        "level": level,
        "service": SERVICE,
        "message": message,
        **fields,
    }
    print(json.dumps(entry, ensure_ascii=False))


def number(name, default):
    return int(os.environ.get(name, default))


def count(value):
    if isinstance(value, bool) or not isinstance(value, int) or value < 0:
        raise ValueError(f"{value!r} no es un número de recursos o de peticiones")
    return value


def instant(value):
    when = datetime.fromisoformat(value)
    if when.tzinfo is None:
        raise ValueError(f"{value} no lleva zona horaria")
    return when.astimezone(UTC).isoformat().replace("+00:00", "Z")


def parse(body):
    """Lee el data mart y comprueba su forma. Lanza ``ValueError`` si no es la esperada."""
    try:
        mart = json.loads(body)
        rows = [
            {
                "zoneId": str(uuid.UUID(row["zoneId"])),
                "resourceType": row["resourceType"],
                "demand": count(row["demand"]),
                "available": count(row["available"]),
            }
            for row in mart["rows"]
        ]
        window = {
            "windowStart": instant(mart["windowStart"]),
            "windowEnd": instant(mart["windowEnd"]),
        }
    except (KeyError, TypeError, AttributeError) as error:
        raise ValueError(f"formato inesperado: {error!r}") from error
    if any(row["resourceType"] not in RESOURCE_TYPES for row in rows):
        raise ValueError("resourceType debe ser BIKE o SCOOTER")
    if len({(row["zoneId"], row["resourceType"]) for row in rows}) != len(rows):
        raise ValueError("hay más de una fila para la misma zona y tipo")
    return window, rows


def find_hotspots(rows, min_available, min_demand, target):
    """Aplica la regla de §8.3 y busca de dónde traer recursos.

    Hay déficit si quedan menos de ``min_available`` recursos y ha habido más de ``min_demand`` peticiones.
    Puede dar recursos una zona sin tanta demanda a la que le sobren por encima de ``target``. Primero se
    atiende la zona con más demanda, y lo que se le asigna ya no cuenta para la siguiente.
    """
    surplus = {
        (row["zoneId"], row["resourceType"]): row["available"] - target
        for row in rows
        if row["demand"] <= min_demand and row["available"] > target
    }
    deficits = [
        row
        for row in rows
        if row["available"] < min_available and row["demand"] > min_demand
    ]
    deficits.sort(key=lambda row: (-row["demand"], row["zoneId"], row["resourceType"]))
    hotspots = []
    for row in deficits:
        hotspot = dict(row)
        donors = [
            key
            for key, spare in surplus.items()
            if key[1] == row["resourceType"] and spare > 0
        ]
        if donors:
            donor = min(donors, key=lambda key: (-surplus[key], key[0]))
            quantity = min(target - row["available"], surplus[donor])
            surplus[donor] -= quantity
            hotspot["suggestedFromZoneId"] = donor[0]
            hotspot["suggestedQuantity"] = quantity
        hotspots.append(hotspot)
    return hotspots


def publish(window, hotspot):
    key = ":".join(
        (
            window["windowStart"],
            window["windowEnd"],
            hotspot["zoneId"],
            hotspot["resourceType"],
        )
    )
    event = {
        "eventId": str(uuid.uuid5(NAMESPACE, key)),
        "eventType": "DemandHotspotDetected",
        "schemaVersion": 1,
        "occurredAt": window["windowEnd"],
        "source": SERVICE,
        # Aquí empieza el flujo de recolocación: una correlación por zona, tipo y ventana.
        "correlationId": str(uuid.uuid5(NAMESPACE, f"correlation:{key}")),
        "payload": {**window, **hotspot},
    }
    sns().publish(
        TopicArn=os.environ["DEMAND_TOPIC_ARN"],
        Message=json.dumps(event),
        MessageAttributes={
            "eventType": {
                "DataType": "String",
                "StringValue": event["eventType"],
            }
        },
    )
    log(
        "INFO",
        "DemandHotspotDetected publicado",
        eventId=event["eventId"],
        correlationId=event["correlationId"],
        zoneId=hotspot["zoneId"],
        suggestedFromZoneId=hotspot.get("suggestedFromZoneId"),
    )


def process(bucket, key):
    body = s3().get_object(Bucket=bucket, Key=key)["Body"].read()
    try:
        window, rows = parse(body)
    except ValueError as error:
        # No se arregla reintentando: se registra y se espera a la siguiente ventana.
        log("ERROR", f"Data mart de demanda no válido: {error}", key=key)
        return 0
    hotspots = find_hotspots(
        rows,
        number("MIN_AVAILABLE", "3"),
        number("MIN_DEMAND", "10"),
        number("TARGET_AVAILABLE", "5"),
    )
    for hotspot in hotspots:
        publish(window, hotspot)
    log("INFO", f"{len(rows)} filas, {len(hotspots)} zonas con déficit", key=key)
    return len(hotspots)


def handler(event, context):
    """Un fallo de S3 o de SNS se propaga: AWS reintenta la invocación dos veces y luego la deja en la DLQ."""
    return {
        "hotspots": sum(
            process(
                record["s3"]["bucket"]["name"],
                # S3 envía la clave codificada como en una URL.
                unquote_plus(record["s3"]["object"]["key"]),
            )
            for record in event["Records"]
        )
    }
