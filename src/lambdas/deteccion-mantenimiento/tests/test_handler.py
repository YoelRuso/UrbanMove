import importlib.util
import json
import sys
import uuid
from pathlib import Path

import pytest

import handler

CONTRACTS = Path(__file__).resolve().parents[3] / "contracts" / "events"
RESOURCE = str(uuid.uuid4())


class TransactionCanceled(Exception):
    def __init__(self, code):
        super().__init__(code)
        self.response = {"CancellationReasons": [{"Code": code}, {"Code": "None"}]}


class FakeDynamo:
    """La parte de DynamoDB que usa la Lambda, en memoria."""

    class exceptions:
        TransactionCanceledException = TransactionCanceled

    def __init__(self):
        self.items = {}
        self.conflict = False

    def transact_write_items(self, TransactItems):
        if self.conflict:
            raise TransactionCanceled("TransactionConflict")
        put, update = TransactItems[0]["Put"], TransactItems[1]["Update"]
        assert put["ConditionExpression"] == "attribute_not_exists(pk)"
        if put["Item"]["pk"]["S"] in self.items:
            raise TransactionCanceled("ConditionalCheckFailed")
        self.items[put["Item"]["pk"]["S"]] = put["Item"]
        self.apply(update)

    def update_item(self, **update):
        self.apply(update)

    def get_item(self, TableName, Key, ConsistentRead):
        assert ConsistentRead
        item = self.items.get(Key["pk"]["S"])
        return {"Item": dict(item)} if item else {}

    def apply(self, update):
        item = self.items.setdefault(update["Key"]["pk"]["S"], dict(update["Key"]))
        values = update["ExpressionAttributeValues"]
        words = update["UpdateExpression"].replace(",", "").split()
        while words:
            action = words.pop(0)
            while words and words[0] not in {"ADD", "SET", "REMOVE"}:
                name = words.pop(0)
                if action == "REMOVE":
                    item.pop(name, None)
                    continue
                if action == "SET":
                    assert words.pop(0) == "="
                value = values[words.pop(0)]
                if action == "SET":
                    item[name] = value
                elif "N" in value:
                    previous = int(item.get(name, {"N": "0"})["N"])
                    item[name] = {"N": str(previous + int(value["N"]))}
                else:
                    previous = item.get(name, {"SS": []})["SS"]
                    item[name] = {"SS": sorted({*previous, *value["SS"]})}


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


def message(name, **payload):
    """El ejemplo del contrato, con otro ``eventId`` y para el recurso de estas pruebas."""
    event = json.loads((CONTRACTS / "examples" / f"{name}.json").read_text("utf-8"))
    event["eventId"] = str(uuid.uuid4())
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

    assert db.items[f"RESOURCE#{RESOURCE}"]["ridesSinceReview"] == {"N": "1"}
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
    assert db.items[f"RESOURCE#{RESOURCE}"]["ridesSinceReview"] == {"N": "1"}


def test_a_transaction_conflict_is_retried(aws):
    db, _ = aws
    db.conflict = True
    assert run(ride(1)) == [{"itemIdentifier": "m0"}]


def test_only_the_wrong_messages_are_retried(aws):
    old = ride(1) | {"schemaVersion": 2}

    assert run(old, message("RideStarted"), ride(1)) == [{"itemIdentifier": "m0"}]


def test_boto3_is_not_imported_until_it_is_needed():
    assert "boto3" not in sys.modules
