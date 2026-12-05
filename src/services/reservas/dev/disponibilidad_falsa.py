"""Disponibilidad falsa para probar Reservas a mano mientras no exista el servicio real.

Responde a GET /api/v1/availability/{resourceId} como src/contracts/api/disponibilidad.openapi.yaml. Según cómo empiece el
identificador del recurso:

- 00000000-...: 404, el recurso no existe.
- 11111111-...: existe, pero no es reservable.
- 99999999-...: 500, simula que Disponibilidad falla.
- cualquier otro: reservable en la zona ZONE_ID (la zona centro de prueba).

Uso: python disponibilidad_falsa.py [puerto]   (por defecto, 8082)
"""

import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PREFIX = "/api/v1/availability/"
ZONE_ID = "2c3e0000-0000-4000-8000-000000000001"


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if not self.path.startswith(PREFIX):
            self._send(404, None)
            return
        resource_id = self.path[len(PREFIX) :]
        if resource_id.startswith("00000000"):
            self._send(404, None)
        elif resource_id.startswith("99999999"):
            self._send(500, None)
        else:
            reservable = not resource_id.startswith("11111111")
            self._send(
                200,
                {
                    "resourceId": resource_id,
                    "reservable": reservable,
                    "state": "AVAILABLE" if reservable else "REPAIRING",
                    "zoneId": ZONE_ID,
                },
            )

    def _send(self, status, body):
        data = json.dumps(body).encode() if body is not None else b""
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8082
    print(f"Disponibilidad falsa en http://localhost:{port}")
    ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
