"""Da de alta vehículos de prueba publicando VehiclePurchased en LocalStack.

Hace de servicio de Adquisiciones mientras no exista. Necesita LocalStack en marcha y el Terraform
de src/infra/local aplicado.

Uso: python seed_resources.py [número de vehículos]   (por defecto, 6)
"""

import json
import subprocess
import sys
import uuid
from datetime import UTC, datetime

TOPIC = "arn:aws:sns:us-east-1:000000000000:urbanmove-adquisiciones-events"

# Las tres zonas con aparcamiento de src/data/zones.ts.
ZONES = [
    "11112222-3333-4444-5555-666677778888",
    "22223333-4444-4555-8666-777788889999",
    "33334444-5555-4666-8777-888899990000",
]


def vehicle_purchased(index: int) -> dict:
    now = datetime.now(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")
    resource_type, model = ("SCOOTER", "S-200") if index % 2 == 0 else ("BIKE", "B-100")
    return {
        "eventId": str(uuid.uuid4()),
        "eventType": "VehiclePurchased",
        "schemaVersion": 1,
        "occurredAt": now,
        "source": "adquisiciones",
        "correlationId": str(uuid.uuid4()),
        "payload": {
            "resourceId": str(uuid.uuid4()),
            "resourceType": resource_type,
            "model": model,
            "purchasedAt": now,
            "initialZoneId": ZONES[index % len(ZONES)],
        },
    }


def main() -> None:
    count = int(sys.argv[1]) if len(sys.argv) > 1 else 6
    for index in range(count):
        event = vehicle_purchased(index)
        command = ["docker", "exec", "localstack", "awslocal", "sns", "publish"]
        command += ["--topic-arn", TOPIC, "--message", json.dumps(event)]
        subprocess.run(command, check=True, stdout=subprocess.DEVNULL)
        print(f"{event['payload']['resourceType']} {event['payload']['resourceId']}")


if __name__ == "__main__":
    main()
