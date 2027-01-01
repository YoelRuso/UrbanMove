"""Lambda de detección de mantenimiento: avisa cuando un recurso necesita pasar por el taller.

Detecta batería baja (estimada por los minutos de viaje), demasiados usos desde la última revisión y averías
reportadas. Publica ``VehicleBatteryLow`` o ``MaintenanceRequired``; la orden la abre el servicio de
Mantenimiento. Ficha: docs/04-lambdas/deteccion-de-mantenimiento.md.
"""

import json
import os
import time
import uuid
from datetime import UTC, datetime
from functools import cache

SERVICE = "lambda-deteccion"
# Con el mismo hecho sale siempre el mismo eventId: si se publica dos veces, el consumidor descarta la segunda.
NAMESPACE = uuid.uuid5(uuid.NAMESPACE_URL, "https://urbanmove.example/deteccion")
# Los hechos caducan solos. Un recurso que pasa por el taller antes de este plazo no pierde nada.
FACTS_TTL_SECONDS = 365 * 24 * 3600
INCIDENTS_THAT_NEED_WORK = {"BREAKDOWN", "VANDALISM", "BLOCKED"}


@cache
def dynamodb():
    import boto3  # lo trae el runtime; los tests sustituyen esta función

    return boto3.client("dynamodb")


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
    return float(os.environ.get(name, default))


def publish(event_type, key, payload, cause):
    """Publica un evento provocado por ``cause``, del que hereda la correlación y el momento."""
    event = {
        "eventId": str(uuid.uuid5(NAMESPACE, key)),
        "eventType": event_type,
        "schemaVersion": 1,
        "occurredAt": cause["occurredAt"],
        "source": SERVICE,
        "correlationId": cause["correlationId"],
        "payload": payload,
    }
    sns().publish(
        TopicArn=os.environ["DETECTION_TOPIC_ARN"],
        Message=json.dumps(event),
        MessageAttributes={
            "eventType": {"DataType": "String", "StringValue": event_type}
        },
    )
    log(
        "INFO",
        f"{event_type} publicado",
        eventId=event["eventId"],
        correlationId=event["correlationId"],
        resourceId=payload["resourceId"],
    )


def instant(event):
    """El momento en UTC y siempre con la misma forma, para que ordenar el texto sea ordenar por fecha."""
    when = datetime.fromisoformat(event["occurredAt"]).astimezone(UTC)
    return when.isoformat(timespec="microseconds")


def put_fact(resource_id, kind, at, unique, **attributes):
    """Apunta algo que le ha pasado al recurso. Repetirlo escribe el mismo elemento: no cuenta dos veces."""
    dynamodb().put_item(
        TableName=os.environ["STATE_TABLE"],
        Item={
            "resourceId": {"S": resource_id},
            "sk": {"S": f"{kind}#{at}#{unique}"},
            "expiresAt": {"N": str(int(time.time()) + FACTS_TTL_SECONDS)},
            **attributes,
        },
    )


def read_facts(resource_id):
    """Devuelve, por tipo, los hechos del recurso como pares (instante, elemento), del primero al último."""
    facts = {}
    page = {}
    while True:
        result = dynamodb().query(
            TableName=os.environ["STATE_TABLE"],
            KeyConditionExpression="resourceId = :resource",
            ExpressionAttributeValues={":resource": {"S": resource_id}},
            ConsistentRead=True,
            **page,
        )
        for item in result["Items"]:
            kind, at, _ = item["sk"]["S"].split("#", 2)
            facts.setdefault(kind, []).append((at, item))
        if "LastEvaluatedKey" not in result:
            return facts
        page = {"ExclusiveStartKey": result["LastEvaluatedKey"]}


def last(facts, kind):
    return facts[kind][-1][0] if kind in facts else ""


def battery_percent(seconds):
    drained = seconds / 60 * number("BATTERY_DRAIN_PER_MINUTE", "1")
    return max(0, round(100 - drained))


def check_needs(resource_id, cause):
    """Decide a partir de todos los hechos guardados, así que no importa en qué orden hayan llegado."""
    facts = read_facts(resource_id)
    # Con la vuelta al servicio o la cancelación de la orden se cierra el aviso anterior.
    closed = max(last(facts, "RETURN"), last(facts, "CANCEL"))
    recharged = last(facts, "RECHARGE")
    reviewed = last(facts, "REVIEW")
    rides = facts.get("RIDE", [])
    if not any(at > closed for at, _ in rides):
        return  # no se ha usado desde que volvió del taller o se canceló la orden
    seconds = sum(int(ride["seconds"]["N"]) for at, ride in rides if at > recharged)
    percent = battery_percent(seconds)
    if os.environ.get("ESTIMATE_BATTERY", "true") == "true" and percent <= number(
        "LOW_BATTERY_PERCENT", "20"
    ):
        payload = {"resourceId": resource_id, "batteryPercent": percent}
        notify_once(facts, closed, "LOW_BATTERY", "VehicleBatteryLow", payload, cause)
    uses = sum(at > reviewed for at, _ in rides)
    if uses >= number("MAX_RIDES_SINCE_REVIEW", "50"):
        payload = {"resourceId": resource_id, "reason": "EXCESSIVE_USE"}
        notify_once(
            facts, closed, "EXCESSIVE_USE", "MaintenanceRequired", payload, cause
        )


def notify_once(facts, closed, need, event_type, payload, cause):
    """Avisa una vez por necesidad desde que se cerró la orden anterior (``closed``).

    El aviso guarda el último viaje que tuvo en cuenta. Si ese viaje es posterior al cierre, el aviso ya es de
    esta orden aunque el cierre haya llegado después que el viaje.

    Se apunta después de publicar. Si falla entre medias, el reintento publica otra vez el mismo ``eventId``.
    """
    resource_id = payload["resourceId"]
    for at, notice in facts.get("NOTICE", []):
        if not notice["sk"]["S"].endswith(f"#{need}"):
            continue
        last_ride = notice.get("lastRide", {"S": ""})["S"]
        if at == closed or last_ride > closed:
            return
    publish(event_type, f"{resource_id}:{need}:{closed}", payload, cause)
    ride = {"S": last(facts, "RIDE")}
    put_fact(resource_id, "NOTICE", closed, need, lastRide=ride)


def on_ride_finished(event):
    payload = event["payload"]
    seconds = {"N": str(payload["durationSeconds"])}
    put_fact(
        payload["resourceId"], "RIDE", instant(event), event["eventId"], seconds=seconds
    )
    check_needs(payload["resourceId"], event)


def on_incident_reported(event):
    payload = event["payload"]
    if payload["type"] not in INCIDENTS_THAT_NEED_WORK:
        # Un recurso desaparecido no se puede retirar: lo revisa una persona.
        log("INFO", "Incidencia sin orden", incidentId=payload["incidentId"])
        return
    publish(
        "MaintenanceRequired",
        f"incident:{payload['incidentId']}",
        {
            "resourceId": payload["resourceId"],
            "reason": "BREAKDOWN",
            "incidentId": payload["incidentId"],
        },
        event,
    )


def on_task_finished(event):
    """Recargar pone la batería al 100 %; reparar o revisar pone a cero los usos."""
    payload = event["payload"]
    kind = "RECHARGE" if payload["taskType"] == "RECHARGE" else "REVIEW"
    put_fact(payload["resourceId"], kind, instant(event), event["eventId"])


def on_order_closed(event):
    """Desde aquí se puede volver a avisar. Puede haber llegado después de un viaje posterior."""
    resource_id = event["payload"]["resourceId"]
    cancelled = event["eventType"] == "MaintenanceOrderCancelled"
    kind = "CANCEL" if cancelled else "RETURN"
    put_fact(resource_id, kind, instant(event), event["eventId"])
    check_needs(resource_id, event)


HANDLERS = {
    "RideFinished": on_ride_finished,
    "IncidentReported": on_incident_reported,
    "MaintenanceTaskFinished": on_task_finished,
    "VehicleReturnedToService": on_order_closed,
    "MaintenanceOrderCancelled": on_order_closed,
}


def process(body):
    event = json.loads(body)
    handle = HANDLERS.get(event["eventType"])
    if handle is None:
        return
    if event["schemaVersion"] != 1:
        raise ValueError(
            f"schemaVersion {event['schemaVersion']} de {event['eventType']} no soportada"
        )
    handle(event)


def handler(event, context):
    """Procesa un lote de SQS y devuelve solo los mensajes que hay que reintentar.

    Tras tres intentos, el mensaje pasa a la DLQ.
    """
    failures = []
    for record in event["Records"]:
        try:
            process(record["body"])
        # Cualquier fallo de un mensaje se devuelve en batchItemFailures para no reintentar el lote.
        except Exception as error:  # noqa: BLE001
            log(
                "ERROR",
                f"No se pudo procesar: {error!r}",
                messageId=record["messageId"],
            )
            failures.append({"itemIdentifier": record["messageId"]})
    return {"batchItemFailures": failures}
