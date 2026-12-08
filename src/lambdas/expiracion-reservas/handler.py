"""Lambda de expiración de reservas.

EventBridge Scheduler la invoca cada minuto y solo llama al endpoint interno de Reservas, que decide
qué reservas han vencido y publica ``ReservationExpired``. Ficha:
docs/04-lambdas/expiracion-de-reservas.md.
"""

import json
import os
import urllib.request
import uuid
from datetime import UTC, datetime

SERVICE = "expiracion-reservas"
EXPIRE_PATH = "/internal/v1/reservations/expire"
TIMEOUT_SECONDS = 10
# Identidad ficticia de la Lambda en el perfil local de cabeceras. No es un secreto.
SYSTEM_USER_ID = "00000000-0000-4000-8000-00000000e001"


def auth_headers():
    """Identidad con la que la Lambda llama a Reservas.

    Provisional: solo existe el perfil local de cabeceras. Cómo se obtiene el token ``SYSTEM`` en
    AWS está pendiente; cuando se decida, solo cambia esta función. Sin ``DEV_AUTH_HEADERS=true``
    falla en lugar de enviar una identidad que nadie ha comprobado.
    """
    if os.environ.get("DEV_AUTH_HEADERS") != "true":
        raise RuntimeError("La autenticación SYSTEM no está configurada")
    return {"X-User-Id": SYSTEM_USER_ID, "X-Roles": "SYSTEM"}


def log(level, message, correlation_id, **fields):
    entry = {
        "timestamp": datetime.now(UTC).isoformat(),
        "level": level,
        "service": SERVICE,
        "correlationId": correlation_id,
        "message": message,
        **fields,
    }
    print(json.dumps(entry, ensure_ascii=False))


def handler(event, context):
    """Pide a Reservas que expire las reservas vencidas.

    Cualquier fallo se propaga para que la invocación conste como errónea. No reintenta: la
    ejecución del minuto siguiente recoge lo pendiente.
    """
    correlation_id = str(uuid.uuid4())
    try:
        request = urllib.request.Request(
            os.environ["RESERVATIONS_BASE_URL"].rstrip("/") + EXPIRE_PATH,
            method="POST",
            headers={**auth_headers(), "X-Correlation-Id": correlation_id},
        )
        # urlopen lanza HTTPError ante un 4xx o un 5xx.
        with urllib.request.urlopen(request, timeout=TIMEOUT_SECONDS) as response:
            expired = json.load(response)["expired"]
    except Exception as error:
        log("ERROR", f"No se pudieron expirar las reservas: {error!r}", correlation_id)
        raise
    log("INFO", "Expiración ejecutada", correlation_id, expired=expired)
    return {"expired": expired}
