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
# Más que los 14 días que un mensaje puede pasar en una cola SQS.
PROCESSED_TTL_SECONDS = 15 * 24 * 3600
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


def resource_key(resource_id):
    return {"pk": {"S": f"RESOURCE#{resource_id}"}}


def apply_once(event, expression, values):
    """Actualiza el recurso y apunta el ``eventId`` a la vez: una entrega repetida no cuenta dos veces."""
    try:
        dynamodb().transact_write_items(
            TransactItems=[
                {
                    "Put": {
                        "TableName": os.environ["STATE_TABLE"],
                        "Item": {
                            "pk": {"S": f"EVENT#{event['eventId']}"},
                            "expiresAt": {
                                "N": str(int(time.time()) + PROCESSED_TTL_SECONDS)
                            },
                        },
                        "ConditionExpression": "attribute_not_exists(pk)",
                    }
                },
                {
                    "Update": {
                        "TableName": os.environ["STATE_TABLE"],
                        "Key": resource_key(event["payload"]["resourceId"]),
                        "UpdateExpression": expression,
                        "ExpressionAttributeValues": values,
                    }
                },
            ]
        )
    except dynamodb().exceptions.TransactionCanceledException as error:
        reasons = error.response.get("CancellationReasons", [])
        if not reasons or reasons[0].get("Code") != "ConditionalCheckFailed":
            raise  # conflicto con otra ejecución: el mensaje se reintenta


def read_state(resource_id):
    item = (
        dynamodb()
        .get_item(
            TableName=os.environ["STATE_TABLE"],
            Key=resource_key(resource_id),
            ConsistentRead=True,
        )
        .get("Item", {})
    )
    return {
        "seconds": int(item.get("secondsSinceRecharge", {"N": "0"})["N"]),
        "rides": int(item.get("ridesSinceReview", {"N": "0"})["N"]),
        "cycle": int(item.get("serviceCycle", {"N": "0"})["N"]),
        "notified": set(item.get("notified", {"SS": []})["SS"]),
    }


def battery_percent(seconds):
    drained = seconds / 60 * number("BATTERY_DRAIN_PER_MINUTE", "1")
    return max(0, round(100 - drained))


def notify_once(resource_id, state, need, event_type, payload, cause):
    """Avisa una sola vez por necesidad hasta que el recurso vuelva del taller (``cycle``).

    Se marca después de publicar. Si falla entre medias, el reintento publica otra vez el mismo ``eventId``.
    """
    if need in state["notified"]:
        return
    publish(event_type, f"{resource_id}:{need}:{state['cycle']}", payload, cause)
    dynamodb().update_item(
        TableName=os.environ["STATE_TABLE"],
        Key=resource_key(resource_id),
        UpdateExpression="ADD notified :need",
        ExpressionAttributeValues={":need": {"SS": [need]}},
    )


def on_ride_finished(event):
    payload = event["payload"]
    resource_id = payload["resourceId"]
    apply_once(
        event,
        "ADD secondsSinceRecharge :seconds, ridesSinceReview :one",
        {":seconds": {"N": str(payload["durationSeconds"])}, ":one": {"N": "1"}},
    )
    # Se evalúa aunque el viaje ya estuviera contado: puede ser el reintento de un aviso que falló.
    state = read_state(resource_id)
    percent = battery_percent(state["seconds"])
    if os.environ.get("ESTIMATE_BATTERY", "true") == "true" and percent <= number(
        "LOW_BATTERY_PERCENT", "20"
    ):
        notify_once(
            resource_id,
            state,
            "LOW_BATTERY",
            "VehicleBatteryLow",
            {"resourceId": resource_id, "batteryPercent": percent},
            event,
        )
    if state["rides"] >= number("MAX_RIDES_SINCE_REVIEW", "50"):
        notify_once(
            resource_id,
            state,
            "EXCESSIVE_USE",
            "MaintenanceRequired",
            {"resourceId": resource_id, "reason": "EXCESSIVE_USE"},
            event,
        )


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
    recharged = event["payload"]["taskType"] == "RECHARGE"
    counter = "secondsSinceRecharge" if recharged else "ridesSinceReview"
    apply_once(event, f"SET {counter} = :zero", {":zero": {"N": "0"}})


def on_returned_to_service(event):
    """Empieza otro ciclo: si algo sigue mal, el próximo viaje vuelve a avisar."""
    apply_once(event, "REMOVE notified ADD serviceCycle :one", {":one": {"N": "1"}})


HANDLERS = {
    "RideFinished": on_ride_finished,
    "IncidentReported": on_incident_reported,
    "MaintenanceTaskFinished": on_task_finished,
    "VehicleReturnedToService": on_returned_to_service,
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
