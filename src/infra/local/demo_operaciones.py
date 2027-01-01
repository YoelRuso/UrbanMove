"""Recorre los flujos de mantenimiento y de recolocación contra el entorno local y comprueba cada paso.

Solo usa la biblioteca estándar. Requisitos y explicación: docs/07-devops/probar-operaciones-en-local.md.
"""

import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import UTC, datetime, timedelta
from pathlib import Path

IDENTITY = "http://localhost:8086"
ACQUISITIONS = "http://localhost:8087/api/v1/acquisitions"
MAINTENANCE = "http://localhost:8088/api/v1/maintenance-orders"
RELOCATION = "http://localhost:8089/api/v1/relocation-orders"
INCIDENTS = "http://localhost:8090/api/v1/incidents"
INVENTORY = "http://localhost:8085/api/v1/assets"
AVAILABILITY = "http://localhost:8082/api/v1/availability"
LOCALSTACK = "http://localhost:4566"

ROOT = Path(__file__).resolve().parents[2]
CENTRE = "11112222-3333-4444-5555-666677778888"
UNIVERSITY = "22223333-4444-4555-8666-777788889999"
# Credenciales del administrador local de docker-compose.yml.
ADMIN = {"email": "admin@urbanmove.local", "password": "solo-para-local"}


def call(method, url, body=None, headers=None, raw=None):
    data = (
        raw
        if raw is not None
        else json.dumps(body).encode()
        if body is not None
        else None
    )
    request = urllib.request.Request(url, data=data, method=method)
    request.add_header("Content-Type", "application/json")
    for name, value in (headers or {}).items():
        request.add_header(name, value)
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            content = response.read()
            is_json = "json" in response.headers.get("Content-Type", "")
            return response.status, json.loads(content) if is_json else content
    except urllib.error.HTTPError as error:
        content = error.read()
        try:
            return error.code, json.loads(content)
        except ValueError:
            return error.code, content


def check(condition, message, detail=""):
    print(f"  {'OK ' if condition else 'MAL'} {message}")
    if not condition:
        sys.exit(f"      {detail}")


def wait_for(message, find, seconds=60):
    """Los eventos tardan: se pregunta hasta que ``find`` devuelve algo."""
    started = time.monotonic()
    while time.monotonic() - started < seconds:
        if found := find():
            print(f"  OK  {message} ({time.monotonic() - started:.0f} s)")
            return found
        time.sleep(1)
    sys.exit(f"  MAL {message}: no ha ocurrido en {seconds} s")


def log_in(credentials):
    status, body = call("POST", f"{IDENTITY}/api/v1/auth/login", credentials)
    check(status == 200, f"Entra {credentials['email']}", body)
    return {"Authorization": f"Bearer {body['accessToken']}"}


def register(role_headers=None):
    credentials = {
        "email": f"demo-{uuid.uuid4().hex[:8]}@urbanmove.local",
        "password": uuid.uuid4().hex,
    }
    status, body = call("POST", f"{IDENTITY}/api/v1/auth/register", credentials)
    check(status == 201, "Se registra una persona", body)
    if role_headers:
        status, answer = call(
            "PUT",
            f"{IDENTITY}/api/v1/users/{body['userId']}/roles",
            {"roles": ["MAINTENANCE"]},
            role_headers,
        )
        check(status in (200, 204), "El administrador le da MAINTENANCE", answer)
    return log_in(credentials)


def once(headers):
    return {**headers, "Idempotency-Key": str(uuid.uuid4())}


def action(headers, url, step, body, expected_status, message):
    status, answer = call("POST", f"{url}/{step}", body or {}, headers)
    check(
        status == 200 and answer["status"] == expected_status,
        f"{message}: {expected_status}",
        answer,
    )
    return answer


def publish_ride(event_type, resource_id, occurred_at, **payload):
    """Publica un evento de Viajes, que aquí no se levanta, a partir del ejemplo de su contrato."""
    example = ROOT / "contracts" / "events" / "examples" / f"{event_type}.json"
    event = json.loads(example.read_text("utf-8"))
    event.update(
        eventId=str(uuid.uuid4()),
        correlationId=str(uuid.uuid4()),
        occurredAt=occurred_at.isoformat().replace("+00:00", "Z"),
    )
    event["payload"].update(resourceId=resource_id, **payload)
    if event_type == "RideStarted":
        # La reserva del ejemplo no existe: con ella, el mensaje acabaría en la DLQ de Reservas.
        event["payload"]["reservationId"] = None
    form = urllib.parse.urlencode(
        {
            "Action": "Publish",
            "Version": "2010-03-31",
            "TopicArn": "arn:aws:sns:us-east-1:000000000000:urbanmove-viajes-events",
            "Message": json.dumps(event),
        }
    ).encode()
    status, answer = call(
        "POST",
        LOCALSTACK,
        raw=form,
        headers={"Content-Type": "application/x-www-form-urlencoded"} | aws("sns"),
    )
    check(status == 200, f"Se publica {event_type}", answer)


def aws(service):
    """LocalStack solo mira la firma para saber a qué servicio va la petición: no la valida."""
    scope = f"test/20260101/us-east-1/{service}/aws4_request"
    return {
        "Authorization": f"AWS4-HMAC-SHA256 Credential={scope}, "
        "SignedHeaders=host, Signature=local"
    }


def write_demand_mart():
    """Escribe el data mart de la última hora con el formato propuesto y un déficit en el Centro."""
    sample = ROOT / "lambdas" / "recolocacion" / "dev" / "demanda_ejemplo.json"
    mart = json.loads(sample.read_text("utf-8"))
    end = datetime.now(UTC).replace(microsecond=0)
    mart["windowStart"] = (end - timedelta(hours=1)).isoformat().replace("+00:00", "Z")
    mart["windowEnd"] = end.isoformat().replace("+00:00", "Z")
    key = f"curated/domain%3Ddemand/demo-{end:%Y%m%dT%H%M%S}.json"
    status, answer = call(
        "PUT",
        f"{LOCALSTACK}/urbanmove-datalake/{key}",
        body=mart,
        headers=aws("s3"),
    )
    check(status == 200, "Se escribe el data mart de demanda", answer)


def find_order(headers, resource_id):
    status, page = call("GET", f"{MAINTENANCE}?resourceId={resource_id}", None, headers)
    active = [
        o for o in page.get("items", []) if o["status"] in ("OPEN", "IN_PROGRESS")
    ]
    return active[0] if status == 200 and active else None


def wait_for_state(headers, resource_id, state, zone=None):
    def in_state():
        status, answer = call("GET", f"{AVAILABILITY}/{resource_id}", None, headers)
        return (
            status == 200
            and answer["state"] == state
            and zone in (None, answer["zoneId"])
        )

    where = " en su nueva zona" if zone else ""
    wait_for(f"Disponibilidad lo tiene {state}{where}", in_state)


def try_to_withdraw_in_use(headers, resource_id):
    """Con el vehículo en marcha no se puede retirar. Cancela la orden y devuelve cuándo lo hizo."""
    status, order = call(
        "POST",
        MAINTENANCE,
        {"resourceId": resource_id, "type": "INSPECTION"},
        once(headers),
    )
    check(status == 201, "Se abre una orden a mano", order)
    url = f"{MAINTENANCE}/{order['id']}"
    status, answer = call("POST", f"{url}/withdraw", {}, headers)
    check(
        status == 409 and answer["code"] == "RESOURCE_BUSY",
        "No se puede retirar un vehículo en uso",
        answer,
    )
    cancelled = action(headers, url, "cancel", None, "CANCELLED", "Se cancela la orden")
    return datetime.fromisoformat(cancelled["closedAt"])


def repair(headers, order, task_type):
    """De la orden abierta a la vuelta al servicio, como lo haría la app de mantenimiento."""
    url = f"{MAINTENANCE}/{order['id']}"
    action(headers, url, "assign", None, "OPEN", "Se asigna la orden")
    action(headers, url, "withdraw", None, "IN_PROGRESS", "Se retira el recurso")
    wait_for_state(headers, order["resourceId"], "WITHDRAWN")
    status, answer = call(
        "POST", f"{url}/return", {"zoneId": UNIVERSITY}, once(headers)
    )
    check(status == 409, "No se puede devolver sin haberlo arreglado", answer)
    started = action(
        headers, url, "tasks", {"type": task_type}, "IN_PROGRESS", "Empieza la tarea"
    )
    task = started["tasks"][-1]["id"]
    action(
        headers,
        url,
        f"tasks/{task}/finish",
        {"notes": "Demostración"},
        "IN_PROGRESS",
        "Termina la tarea",
    )
    action(headers, url, "return", {"zoneId": UNIVERSITY}, "COMPLETED", "Vuelve")
    wait_for_state(headers, order["resourceId"], "AVAILABLE", UNIVERSITY)


def main():
    print("1. Identidad")
    operator = register(role_headers=log_in(ADMIN))
    citizen = register()
    status, answer = call("GET", MAINTENANCE, None, citizen)
    check(status == 403, "Un usuario normal no ve las órdenes", answer)
    status, answer = call("GET", MAINTENANCE)
    check(status == 401, "Sin token no se entra", answer)

    print("2. Adquisiciones e Inventario")
    purchase = {
        "resourceType": "SCOOTER",
        "model": "Demo S1",
        "quantity": 2,
        "initialZoneId": CENTRE,
    }
    headers = once(operator)
    status, bought = call("POST", ACQUISITIONS, purchase, headers)
    check(status == 201, "Se compran dos patinetes", bought)
    status, again = call("POST", ACQUISITIONS, purchase, headers)
    check(again.get("id") == bought["id"], "Repetir la petición no compra más", again)
    broken, tired = bought["resourceIds"]
    wait_for(
        "Inventario da de alta los dos",
        lambda: all(
            call("GET", f"{INVENTORY}/{r}", None, operator)[0] == 200
            for r in (broken, tired)
        ),
    )
    for resource in (broken, tired):
        wait_for_state(operator, resource, "AVAILABLE")

    print("3. Mantenimiento por una avería")
    status, incident = call(
        "POST",
        INCIDENTS,
        {"resourceId": broken, "type": "BREAKDOWN", "description": "No frena"},
        once(citizen),
    )
    check(status == 201, "Un usuario avisa de una avería", incident)
    order = wait_for("Se abre la orden sola", lambda: find_order(operator, broken))
    check(order["reason"] == "BREAKDOWN", "El motivo es la avería", order)
    repair(operator, order, "REPAIR")
    action(
        operator,
        f"{INCIDENTS}/{incident['id']}",
        "resolve",
        {"resolution": "Freno cambiado"},
        "RESOLVED",
        "Se resuelve la incidencia",
    )

    print("4. Mantenimiento por batería baja")
    publish_ride("RideStarted", tired, datetime.now(UTC))
    wait_for_state(operator, tired, "IN_USE")
    cancelled_at = try_to_withdraw_in_use(operator, tired)
    # Después de cancelar, aunque los relojes de Docker y del equipo no vayan a la par.
    ride_end = cancelled_at + timedelta(seconds=1)
    publish_ride("RideFinished", tired, ride_end, durationSeconds=85 * 60)
    wait_for_state(operator, tired, "LOW_BATTERY")
    order = wait_for("Se abre la orden sola", lambda: find_order(operator, tired))
    check(order["reason"] == "LOW_BATTERY", "El motivo es la batería", order)
    repair(operator, order, "RECHARGE")

    print("5. Recolocación por demanda")
    bikes = {
        "resourceType": "BIKE",
        "model": "Demo B1",
        "quantity": 3,
        "initialZoneId": UNIVERSITY,
    }
    status, bought = call("POST", ACQUISITIONS, bikes, once(operator))
    check(status == 201, "Se compran tres bicicletas en Universidad", bought)
    moved = bought["resourceIds"]
    for resource in moved:
        wait_for_state(operator, resource, "AVAILABLE")

    active = f"{RELOCATION}?toZoneId={CENTRE}&size=100"

    def open_orders():
        page = call("GET", active, None, operator)[1]
        return [
            o
            for o in page["items"]
            if o["status"] in ("OPEN", "ASSIGNED") and o["resourceType"] == "BIKE"
        ]

    for order in open_orders():  # de una demostración anterior a medias
        call("POST", f"{RELOCATION}/{order['id']}/cancel", {}, operator)
    write_demand_mart()
    order = wait_for("Se propone una orden sola", open_orders)[0]
    check(
        order["fromZoneId"] == UNIVERSITY and order["quantity"] == 4,
        "Trae 4 bicicletas de la zona a la que le sobran",
        order,
    )
    url = f"{RELOCATION}/{order['id']}"
    action(operator, url, "assign", None, "ASSIGNED", "Se asigna la orden")
    action(operator, url, "start", None, "IN_PROGRESS", "Empieza el traslado")
    action(
        operator,
        url,
        "complete",
        {"resourceIds": moved},
        "COMPLETED",
        "Se completa con las 3 que cabían",
    )
    for resource in moved:
        wait_for_state(operator, resource, "AVAILABLE", CENTRE)
    print("Todo correcto.")


if __name__ == "__main__":
    main()
