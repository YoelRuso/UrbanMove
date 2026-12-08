"""Lambda de ingesta analítica: copia los eventos de dominio al Data Lake.

Cada mensaje se guarda tal cual en ``raw/``. Si cumple su contrato se escribe además en
``trusted/``; si no, en ``rejected/``. Ficha: docs/04-lambdas/ingesta-analitica.md.
"""

import json
import os
import re
from datetime import UTC, datetime
from functools import cache
from pathlib import Path

import schema

SERVICE = "ingesta-analitica"
SCHEMAS = Path(os.environ.get("SCHEMAS_DIR", Path(__file__).parent / "schemas"))


@cache
def s3():
    import boto3  # lo trae el runtime; los tests sustituyen esta función

    return boto3.client("s3")


@cache
def load_schema(name):
    return json.loads((SCHEMAS / name).read_text(encoding="utf-8"))


def log(level, message, **fields):
    entry = {
        "timestamp": datetime.now(UTC).isoformat(),
        "level": level,
        "service": SERVICE,
        "message": message,
        **fields,
    }
    print(json.dumps(entry, ensure_ascii=False))


def parse(body):
    try:
        event = json.loads(body)
    except ValueError:
        return None
    return event if isinstance(event, dict) else None


def partition(event, message_id):
    """Ruta del objeto: fecha, productor y tipo, y el ``eventId`` como nombre.

    Sale solo del evento, así que una entrega repetida sobrescribe el mismo objeto. Los valores
    vienen de fuera: si no tienen la forma esperada, el mensaje va a ``unparsed/``.
    """
    try:
        source, event_type = event["source"], event["eventType"]
        event_id = event["eventId"]
        when = datetime.fromisoformat(event["occurredAt"]).astimezone(UTC)
        safe = (
            re.fullmatch(r"[a-z][a-z0-9-]*", source)
            and re.fullmatch(r"[A-Za-z]+", event_type)
            and re.fullmatch(r"[0-9a-fA-F-]{36}", event_id)
        )
    except (KeyError, TypeError, ValueError):
        safe = False
    if not safe:
        return f"unparsed/{message_id}.json"
    return (
        f"year={when:%Y}/month={when:%m}/day={when:%d}/"
        f"source={source}/event_type={event_type}/{event_id}.json"
    )


def check(event):
    """Devuelve el motivo del rechazo, o ``None`` si el evento cumple su contrato."""
    if event is None:
        return "No es un objeto JSON"
    name = f"{event.get('eventType')}.v{event.get('schemaVersion')}.json"
    if (
        not re.fullmatch(r"[A-Za-z]+\.v\d+\.json", name)
        or not (SCHEMAS / name).is_file()
    ):
        return f"Sin contrato para {name}"
    try:
        schema.validate(event, load_schema(name), load_schema)
    except schema.Invalid as error:
        return str(error)
    return None


def put(key, body):
    s3().put_object(
        Bucket=os.environ["DATALAKE_BUCKET"],
        Key=key,
        Body=body.encode("utf-8"),
        ContentType="application/json",
    )


def ingest(body, message_id):
    event = parse(body)
    path = partition(event, message_id)
    put(f"raw/{path}", body)
    reason = check(event)
    fields = {
        name: event.get(name)
        for name in ("eventId", "eventType", "correlationId")
        if event
    }
    if reason:
        put(f"rejected/{path}", json.dumps({"reason": reason, "body": body}))
        log("WARN", f"Evento rechazado: {reason}", **fields)
    else:
        put(f"trusted/{path}", json.dumps(event, ensure_ascii=False))
        log("INFO", "Evento ingerido", **fields)


def handler(event, context):
    """Procesa un lote de SQS y devuelve solo los mensajes que hay que reintentar.

    Un evento inválido no se reintenta, porque no va a cambiar. Un fallo al escribir en S3 sí, y
    tras tres intentos el mensaje pasa a la DLQ.
    """
    failures = []
    for record in event["Records"]:
        try:
            ingest(record["body"], record["messageId"])
        # Cualquier fallo de un mensaje se devuelve en batchItemFailures para no reintentar el lote.
        except Exception as error:  # noqa: BLE001
            log(
                "ERROR", f"No se pudo ingerir: {error!r}", messageId=record["messageId"]
            )
            failures.append({"itemIdentifier": record["messageId"]})
    return {"batchItemFailures": failures}
