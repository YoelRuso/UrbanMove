"""Catálogo de zonas falso para probar Viajes a mano mientras no exista el servicio real.

Responde a GET /api/v1/zones/{zoneId} como src/contracts/api/zonas.openapi.yaml. Según cómo empiece el
identificador de la zona:

- 00000000-...: 404, la zona no existe.
- 11111111-...: existe, pero no se puede aparcar en ella.
- 99999999-...: 500, simula que Zonas falla.
- cualquier otro: existe y se puede aparcar.

Uso: python zonas_falsa.py [puerto]   (por defecto, 8084)
"""

import json
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PREFIX = "/api/v1/zones/"


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if not self.path.startswith(PREFIX):
            self._send(404, None)
            return
        zone_id = self.path[len(PREFIX) :]
        if zone_id.startswith("00000000"):
            self._send(404, None)
        elif zone_id.startswith("99999999"):
            self._send(500, None)
        else:
            self._send(
                200,
                {
                    "id": zone_id,
                    "name": f"Zona de prueba {zone_id[:8]}",
                    "parkingAllowed": not zone_id.startswith("11111111"),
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
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8084
    print(f"Zonas falsa en http://localhost:{port}")
    ThreadingHTTPServer(("127.0.0.1", port), Handler).serve_forever()
