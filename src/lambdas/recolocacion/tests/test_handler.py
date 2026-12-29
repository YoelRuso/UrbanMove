import importlib.util
import io
import json
from pathlib import Path

import pytest

import handler

CONTRACTS = Path(__file__).resolve().parents[3] / "contracts" / "events"
SAMPLE = Path(__file__).resolve().parents[1] / "dev" / "demanda_ejemplo.json"
A, B, C, D = (f"{n}0000000-0000-4000-8000-000000000000" for n in "1234")


class FakeS3:
    def __init__(self):
        self.objects = {}

    def get_object(self, Bucket, Key):
        return {"Body": io.BytesIO(self.objects[(Bucket, Key)].encode("utf-8"))}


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
    lake, bus = FakeS3(), FakeSns()
    monkeypatch.setattr(handler, "s3", lambda: lake)
    monkeypatch.setattr(handler, "sns", lambda: bus)
    monkeypatch.setenv("DEMAND_TOPIC_ARN", "arn:demand")
    return lake, bus


def row(zone, demand, available, kind="BIKE"):
    return {
        "zoneId": zone,
        "resourceType": kind,
        "demand": demand,
        "available": available,
    }


def hotspots(*rows):
    return handler.find_hotspots(list(rows), 3, 10, 5)


def run(lake, body):
    key = "curated/domain=demand/year=2026/demand.json"
    lake.objects[("lake", key)] = body if isinstance(body, str) else json.dumps(body)
    record = {
        "s3": {
            "bucket": {"name": "lake"},
            "object": {"key": key.replace("=", "%3D")},
        }
    }
    return handler.handler({"Records": [record]}, None)


def assert_valid(event):
    """Lo valida con el mismo código que usa la ingesta para aceptar un evento en el Data Lake."""
    path = CONTRACTS.parents[1] / "lambdas" / "ingesta-analitica" / "schema.py"
    spec = importlib.util.spec_from_file_location("ingestion_schema", path)
    schema = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(schema)

    def load(name):
        return json.loads((CONTRACTS / name).read_text("utf-8"))

    schema.validate(event, load(f"{event['eventType']}.v1.json"), load)


@pytest.mark.parametrize(
    ("demand", "available", "expected"),
    [(11, 2, 1), (10, 2, 0), (11, 3, 0), (40, 0, 1)],
)
def test_the_rule_of_the_statement(demand, available, expected):
    assert len(hotspots(row(A, demand, available))) == expected


def test_takes_from_the_zone_with_the_largest_surplus():
    result = hotspots(row(A, 20, 1), row(B, 2, 8), row(C, 2, 12))

    assert result[0]["suggestedFromZoneId"] == C
    assert result[0]["suggestedQuantity"] == 4


def test_never_leaves_the_donor_below_the_target():
    assert hotspots(row(A, 20, 0), row(B, 2, 7))[0]["suggestedQuantity"] == 2


def test_does_not_take_from_busy_zones_nor_from_other_vehicle_types():
    result = hotspots(row(A, 20, 0), row(B, 30, 20), row(C, 0, 20, "SCOOTER"))

    assert len(result) == 1
    assert "suggestedFromZoneId" not in result[0]


def test_two_zones_do_not_get_the_same_vehicles():
    result = hotspots(row(A, 20, 0), row(B, 40, 0), row(C, 0, 11), row(D, 0, 7))

    assert [
        (h["zoneId"], h["suggestedFromZoneId"], h["suggestedQuantity"]) for h in result
    ] == [
        (B, C, 5),
        (A, D, 2),
    ]


def test_publishes_a_valid_event_from_the_sample_data_mart(aws):
    lake, bus = aws

    assert run(lake, SAMPLE.read_text("utf-8")) == {"hotspots": 1}

    event = bus.events[0]
    assert_valid(event)
    assert event["source"] == "lambda-recolocacion"
    assert event["payload"]["suggestedQuantity"] == 4


def test_recalculating_the_same_window_repeats_the_event_id(aws):
    lake, bus = aws
    run(lake, SAMPLE.read_text("utf-8"))
    run(lake, SAMPLE.read_text("utf-8"))

    assert bus.events[0] == bus.events[1]


def test_another_window_with_the_same_start_is_another_event(aws):
    lake, bus = aws
    mart = json.loads(SAMPLE.read_text("utf-8"))
    run(lake, mart)
    run(lake, mart | {"windowEnd": "2026-12-02T10:00:00Z"})

    assert bus.events[0]["eventId"] != bus.events[1]["eventId"]


@pytest.mark.parametrize(
    "body",
    [
        "no es json",
        "[]",
        {"rows": []},
        {
            "windowStart": "2026-12-02T08:00:00",
            "windowEnd": "2026-12-02T09:00:00",
            "rows": [],
        },
        {
            "windowStart": "2026-12-02T08:00:00Z",
            "windowEnd": "2026-12-02T09:00:00Z",
            "rows": [row(A, 20, 0), row(A, 20, 0)],
        },
        {
            "windowStart": "2026-12-02T08:00:00Z",
            "windowEnd": "2026-12-02T09:00:00Z",
            "rows": [row(A, "20", 0)],
        },
    ],
)
def test_an_invalid_data_mart_is_logged_and_not_retried(aws, capsys, body):
    lake, bus = aws

    assert run(lake, body) == {"hotspots": 0}

    assert bus.events == []
    assert '"level": "ERROR"' in capsys.readouterr().out


def test_a_bus_failure_is_propagated_so_that_aws_retries(aws):
    lake, bus = aws
    bus.fail = True

    with pytest.raises(OSError):
        run(lake, SAMPLE.read_text("utf-8"))
