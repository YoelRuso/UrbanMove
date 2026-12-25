import json
import threading
import urllib.error
from http.server import BaseHTTPRequestHandler, HTTPServer

import pytest

import handler


@pytest.fixture
def reservations(monkeypatch):
    """Reservas falsa en un puerto libre: guarda las peticiones y responde lo que se le diga."""
    state = {"status": 200, "body": {"expired": 2}, "requests": []}

    class Fake(BaseHTTPRequestHandler):
        def do_POST(self):
            state["requests"].append((self.path, self.headers))
            self.send_response(state["status"])
            self.end_headers()
            self.wfile.write(json.dumps(state["body"]).encode())

        def log_message(self, *args):
            pass

    server = HTTPServer(("127.0.0.1", 0), Fake)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    url = f"http://127.0.0.1:{server.server_port}/"
    monkeypatch.setenv("RESERVATIONS_BASE_URL", url)
    monkeypatch.setenv("DEV_AUTH_HEADERS", "true")
    yield state
    server.shutdown()
    server.server_close()


def logged(capsys):
    return json.loads(capsys.readouterr().out.strip())


def test_calls_expire_endpoint_as_system(reservations, capsys):
    assert handler.handler({}, None) == {"expired": 2}

    [(path, headers)] = reservations["requests"]
    assert path == "/internal/v1/reservations/expire"
    assert headers["X-Roles"] == "SYSTEM"
    assert headers["X-User-Id"] == handler.SYSTEM_USER_ID
    entry = logged(capsys)
    assert entry["correlationId"] == headers["X-Correlation-Id"]
    assert entry["expired"] == 2
    assert entry["service"] == "expiracion-reservas"


@pytest.mark.parametrize("status", [401, 500])
def test_fails_when_reservations_rejects_or_breaks(reservations, capsys, status):
    reservations["status"] = status

    with pytest.raises(urllib.error.HTTPError):
        handler.handler({}, None)

    assert logged(capsys)["level"] == "ERROR"
    assert len(reservations["requests"]) == 1


def test_does_not_call_without_configured_identity(reservations, monkeypatch):
    monkeypatch.delenv("DEV_AUTH_HEADERS")

    with pytest.raises(RuntimeError):
        handler.handler({}, None)

    assert reservations["requests"] == []
