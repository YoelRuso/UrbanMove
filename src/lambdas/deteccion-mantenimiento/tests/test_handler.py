import importlib.util
import itertools
import json
import sys
import uuid
from datetime import UTC, datetime, timedelta
from pathlib import Path

import pytest

import handler

CONTRACTS = Path(__file__).resolve().parents[3] / "contracts" / "events"
RESOURCE = str(uuid.uuid4())


class FakeDynamo:
    """La parte de DynamoDB que usa la Lambda, en memoria y con páginas pequeñas."""

    def __init__(self):
        self.items = {}
        self.fail = False

    def put_item(self, TableName, Item):
        if self.fail:
            raise OSError("DynamoDB no responde")
        self.items[(Item["resourceId"]["S"], Item["sk"]["S"])] = Item

    def query(
        self,
        TableName,
        KeyConditionExpression,
        ExpressionAttributeValues,
        ConsistentRead,
        ExclusiveStartKey="",
    ):
        assert ConsistentRead
        resource = ExpressionAttributeValues[":resource"]["S"]
        keys = sorted(k for k in self.items if k[0] == resource)
        keys = [k for k in keys if k[1] > ExclusiveStartKey]
        result = {"Items": [self.items[k] for k in keys[:2]]}
        return result | {"LastEvaluatedKey": keys[1][1]} if len(keys) > 2 else result

    def count(self, kind):
        return sum(sk.startswith(f"{kind}#") for _, sk in self.items)


class FakeSns:
    def __init__(self):
        self.events = []
        self.fail = False

    def publish(self, TopicArn, Message, MessageAttributes):
        if self.fail:
            raise OSError("SNS no responde")
        event = json.loads(Message)
        assert MessageAttributes["eventType"]["StringValue"] == event["eventType"]
        self.events.append(event)


@pytest.fixture
def aws(monkeypatch):
    db, bus = FakeDynamo(), FakeSns()
    monkeypatch.setattr(handler, "dynamodb", lambda: db)
    monkeypatch.setattr(handler, "sns", lambda: bus)
    monkeypatch.setenv("STATE_TABLE", "state")
    monkeypatch.setenv("DETECTION_TOPIC_ARN", "arn:detection")
    return db, bus


clock = itertools.count()


def message(name, **payload):
    """El ejemplo del contrato, con otro ``eventId``, un minuto después del anterior y para este recurso."""
    event = json.loads((CONTRACTS / "examples" / f"{name}.json").read_text("utf-8"))
    event["eventId"] = str(uuid.uuid4())
    at = datetime(2026, 12, 2, tzinfo=UTC) + timedelta(minutes=next(clock))
    event["occurredAt"] = at.isoformat().replace("+00:00", "Z")
    event["payload"].update({"resourceId": RESOURCE, **payload})
    return event


def run(*events):
    records = [
        {"messageId": f"m{i}", "body": json.dumps(event)}
        for i, event in enumerate(events)
    ]
    return handler.handler({"Records": records}, None)["batchItemFailures"]


def ride(minutes):
    return message("RideFinished", durationSeconds=minutes * 60)


def assert_valid(event):
    """Lo valida con el mismo código que usa la ingesta para aceptar un evento en el Data Lake."""
    path = CONTRACTS.parents[1] / "lambdas" / "ingesta-analitica" / "schema.py"
    spec = importlib.util.spec_from_file_location("ingestion_schema", path)
    schema = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(schema)

    def load(name):
        return json.loads((CONTRACTS / name).read_text("utf-8"))

    schema.validate(event, load(f"{event['eventType']}.v1.json"), load)


def test_warns_once_when_the_estimated_battery_is_low(aws):
    _, bus = aws

    assert run(ride(50)) == []
    assert bus.events == []
    last = ride(35)
    assert run(last, ride(5)) == []

    assert [e["eventType"] for e in bus.events] == ["VehicleBatteryLow"]
    assert bus.events[0]["payload"] == {"resourceId": RESOURCE, "batteryPercent": 15}
    assert bus.events[0]["correlationId"] == last["correlationId"]
    assert_valid(bus.events[0])


def test_the_estimate_is_never_negative_and_can_be_disabled(aws, monkeypatch):
    _, bus = aws
    run(ride(500))
    assert bus.events[0]["payload"]["batteryPercent"] == 0

    monkeypatch.setenv("ESTIMATE_BATTERY", "false")
    bus.events.clear()
    run(message("VehicleReturnedToService"), ride(1))
    assert bus.events == []


def test_a_repeated_ride_counts_once(aws):
    db, bus = aws
    repeated = ride(45)

    assert run(repeated, repeated, repeated) == []

    assert db.count("RIDE") == 1
    assert bus.events == []


def test_warns_about_excessive_use(aws, monkeypatch):
    _, bus = aws
    monkeypatch.setenv("MAX_RIDES_SINCE_REVIEW", "3")

    run(ride(1), ride(1))
    assert bus.events == []
    run(ride(1), ride(1))

    assert [e["payload"]["reason"] for e in bus.events] == ["EXCESSIVE_USE"]
    assert_valid(bus.events[0])


def test_after_a_recharge_it_starts_counting_again(aws):
    _, bus = aws
    run(ride(90))
    run(
        message("MaintenanceTaskFinished", taskType="RECHARGE"),
        message("VehicleReturnedToService"),
    )

    run(ride(50))
    assert len(bus.events) == 1
    run(ride(40))

    assert len(bus.events) == 2
    assert bus.events[0]["eventId"] != bus.events[1]["eventId"]


def test_warns_again_if_it_returns_without_being_recharged(aws):
    _, bus = aws
    run(ride(90))

    run(
        message("MaintenanceTaskFinished", taskType="REPAIR"),
        message("VehicleReturnedToService"),
        ride(1),
    )

    assert [e["eventType"] for e in bus.events] == ["VehicleBatteryLow"] * 2


def test_warns_again_after_the_order_is_cancelled(aws):
    """Cancelar no recarga la batería: el siguiente viaje vuelve a avisar, y solo una vez."""
    _, bus = aws
    run(ride(90))

    run(message("MaintenanceOrderCancelled"))
    assert len(bus.events) == 1
    run(ride(1), ride(1))

    assert [e["eventType"] for e in bus.events] == ["VehicleBatteryLow"] * 2
    assert bus.events[0]["eventId"] != bus.events[1]["eventId"]


def test_a_cancellation_that_arrives_after_the_next_ride_still_warns(aws):
    _, bus = aws
    run(ride(90))
    cancelled, after = message("MaintenanceOrderCancelled"), ride(1)

    run(after)
    assert len(bus.events) == 1
    run(cancelled)

    assert len(bus.events) == 2


def test_a_late_cancellation_does_not_repeat_the_warning(aws):
    """El viaje es posterior a la cancelación pero llega antes: es un solo aviso, no dos."""
    _, bus = aws
    cancelled, after = message("MaintenanceOrderCancelled"), ride(90)

    run(after)
    run(cancelled)
    run(ride(1))

    assert len(bus.events) == 1


def test_after_a_late_cancellation_the_next_one_warns_again(aws):
    _, bus = aws
    cancelled, after = message("MaintenanceOrderCancelled"), ride(90)
    run(after)
    run(cancelled)

    run(message("MaintenanceOrderCancelled"), ride(1))

    assert len(bus.events) == 2
    assert bus.events[0]["eventId"] != bus.events[1]["eventId"]


@pytest.mark.parametrize("kind", ["BREAKDOWN", "VANDALISM", "BLOCKED"])
def test_an_incident_needs_maintenance(aws, kind):
    _, bus = aws
    incident = message("IncidentReported", type=kind)

    run(incident, incident)

    assert bus.events[0]["payload"] == {
        "resourceId": RESOURCE,
        "reason": "BREAKDOWN",
        "incidentId": incident["payload"]["incidentId"],
    }
    assert_valid(bus.events[0])
    assert len({e["eventId"] for e in bus.events}) == 1


@pytest.mark.parametrize("kind", ["MISSING", "OTHER"])
def test_other_incidents_are_for_a_person(aws, kind):
    _, bus = aws
    assert run(message("IncidentReported", type=kind)) == []
    assert bus.events == []


def test_a_failed_warning_is_retried_without_counting_the_ride_twice(aws):
    db, bus = aws
    event = ride(90)
    bus.fail = True
    assert run(event) == [{"itemIdentifier": "m0"}]

    bus.fail = False
    assert run(event) == []

    assert len(bus.events) == 1
    assert db.count("RIDE") == 1


def test_a_database_failure_is_retried(aws):
    db, _ = aws
    db.fail = True
    assert run(ride(1)) == [{"itemIdentifier": "m0"}]


def test_the_order_of_arrival_does_not_matter(aws):
    """SQS no garantiza el orden: una recarga que llega tarde no borra los viajes posteriores."""
    _, bus = aws
    before = ride(50)
    recharge = message("MaintenanceTaskFinished", taskType="RECHARGE")
    back = message("VehicleReturnedToService")
    after = ride(55)

    run(before, back)
    run(recharge, after)
    assert bus.events == []
    run(ride(30))

    assert [e["payload"]["batteryPercent"] for e in bus.events] == [15]


def test_a_ride_from_the_previous_cycle_does_not_warn_again(aws):
    _, bus = aws
    old = ride(90)
    run(old)
    run(
        message("MaintenanceTaskFinished", taskType="REPAIR"),
        message("VehicleReturnedToService"),
    )

    run(old)

    assert len(bus.events) == 1


def test_a_slow_warning_does_not_silence_the_next_cycle(aws):
    """Mientras se publica el aviso, otra ejecución procesa la recarga y la vuelta al servicio."""
    _, bus = aws
    publish = bus.publish
    pending = [
        message("MaintenanceTaskFinished", taskType="RECHARGE"),
        message("VehicleReturnedToService"),
    ]
    first = ride(90)
    first["occurredAt"] = "2026-12-01T00:00:00Z"

    def slow_publish(**kwargs):
        publish(**kwargs)
        while pending:
            assert run(pending.pop(0)) == []

    bus.publish = slow_publish
    run(first)
    run(ride(85))

    assert [e["eventType"] for e in bus.events] == ["VehicleBatteryLow"] * 2
    assert bus.events[0]["eventId"] != bus.events[1]["eventId"]


def test_only_the_wrong_messages_are_retried(aws):
    old = ride(1) | {"schemaVersion": 2}

    assert run(old, message("RideStarted"), ride(1)) == [{"itemIdentifier": "m0"}]


def test_boto3_is_not_imported_until_it_is_needed():
    assert "boto3" not in sys.modules
