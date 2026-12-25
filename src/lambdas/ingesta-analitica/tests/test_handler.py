import json
from pathlib import Path

import pytest

import handler

CONTRACTS = Path(__file__).resolve().parents[3] / "contracts" / "events"
EXAMPLES = sorted((CONTRACTS / "examples").glob("*.json"))


class FakeS3:
    def __init__(self):
        self.objects = {}
        self.fail = False

    def put_object(self, Bucket, Key, Body, ContentType):
        if self.fail:
            raise OSError("S3 no responde")
        self.objects[Key] = Body.decode("utf-8")


@pytest.fixture
def lake(monkeypatch):
    fake = FakeS3()
    monkeypatch.setattr(handler, "s3", lambda: fake)
    monkeypatch.setattr(handler, "SCHEMAS", CONTRACTS)
    monkeypatch.setenv("DATALAKE_BUCKET", "lake")
    handler.load_schema.cache_clear()
    return fake


def run(*bodies):
    records = [{"messageId": f"m{i}", "body": body} for i, body in enumerate(bodies)]
    return handler.handler({"Records": records}, None)["batchItemFailures"]


def example(name="RideStarted"):
    return json.loads((CONTRACTS / "examples" / f"{name}.json").read_text("utf-8"))


def layers(lake):
    return sorted(key.split("/")[0] for key in lake.objects)


@pytest.mark.parametrize("path", EXAMPLES, ids=lambda path: path.stem)
def test_every_contract_example_reaches_trusted(lake, path):
    assert run(path.read_text("utf-8")) == []
    assert layers(lake) == ["raw", "trusted"]


def test_partitions_by_date_source_and_type_and_keeps_raw_untouched(lake):
    body = (CONTRACTS / "examples" / "RideStarted.json").read_text("utf-8")

    run(body)
    run(body)  # entrega repetida: mismos objetos

    event = json.loads(body)
    path = (
        "year=2026/month=12/day=02/source=viajes/event_type=RideStarted/"
        f"{event['eventId']}.json"
    )
    assert sorted(lake.objects) == [f"raw/{path}", f"trusted/{path}"]
    assert lake.objects[f"raw/{path}"] == body


@pytest.mark.parametrize(
    "change",
    [
        lambda e: e["payload"].pop("resourceId"),
        lambda e: e["payload"].update(rideId="no-es-un-uuid"),
        lambda e: e.update(schemaVersion=2),
        lambda e: e.update(eventType="Unknown"),
        lambda e: e.update(occurredAt="ayer"),
    ],
)
def test_invalid_events_are_rejected_without_retry(lake, change):
    event = example()
    change(event)

    assert run(json.dumps(event)) == []
    assert layers(lake) == ["raw", "rejected"]


def test_untrusted_values_do_not_shape_the_key(lake):
    event = example()
    event["source"] = "../../trusted"

    run(json.dumps(event), "esto no es JSON")

    assert sorted(lake.objects) == [
        "raw/unparsed/m0.json",
        "raw/unparsed/m1.json",
        "rejected/unparsed/m0.json",
        "rejected/unparsed/m1.json",
    ]


def test_returns_only_the_failed_messages_for_retry(lake):
    lake.fail = True

    assert run(json.dumps(example())) == [{"itemIdentifier": "m0"}]
