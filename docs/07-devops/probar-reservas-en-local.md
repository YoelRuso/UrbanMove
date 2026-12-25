---
tipo: devops
estado: borrador
responsable: Joel
---

# Probar Reservas a mano en local

Cómo arrancar el servicio de [Reservas](../02-servicios/reservas.md) y lanzarle peticiones reales,
mientras no existan Disponibilidad ni Identidad. No hace falta LocalStack ni el `.env`.

## Qué se usa

- **PostgreSQL temporal.** `spring-boot:test-run` arranca el servicio con `TestReservationsApplication`,
  que levanta un PostgreSQL en Docker con Testcontainers y lo borra al parar. Solo hace falta Docker
  arrancado.
- **Disponibilidad falsa.** `src/services/reservas/dev/disponibilidad_falsa.py`, en el puerto 8082. La
  respuesta depende de cómo empiece el `resourceId`:

  | Empieza por | Respuesta |
  |---|---|
  | `00000000` | 404: el recurso no existe |
  | `11111111` | No reservable |
  | `99999999` | 500: Disponibilidad falla |
  | Otra cosa | Reservable en la zona `2c3e0000-0000-4000-8000-000000000001` |

- **Identidad provisional.** Con `urbanmove.auth.dev-headers=true` el servicio toma el usuario de las
  cabeceras `X-User-Id` y `X-Roles`. Es solo para local: ver la sección API de la ficha.

## Arrancar

En dos terminales, desde `src/services/reservas`:

```bash
python dev/disponibilidad_falsa.py
```

```bash
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--urbanmove.auth.dev-headers=true --urbanmove.reservations.validity=20s"
```

Está listo cuando aparece `Started ReservationsApplication`. La validez de 20 segundos permite ver la
expiración sin esperar 15 minutos.

Si falla con `Could not find a valid Docker environment`, Docker no está arrancado: abre Docker
Desktop, espera a que `docker info` responda y vuelve a lanzar el comando.

## Peticiones

Con Git Bash. En PowerShell, usar `curl.exe` en lugar de `curl`.

```bash
U=http://localhost:8080
ANA="-H X-User-Id:aaaaaaaa-0000-4000-8000-000000000001 -H X-Roles:USER"
LUIS="-H X-User-Id:bbbbbbbb-0000-4000-8000-000000000002 -H X-Roles:USER"
SYSTEM="-H X-User-Id:cccccccc-0000-4000-8000-000000000003 -H X-Roles:SYSTEM"
JSON="-H Content-Type:application/json"
# Crear exige Idempotency-Key: la misma clave devuelve la reserva original.
KEY="-H Idempotency-Key:$(date +%s%N)"

# Ana reserva un recurso: 201. Guarda el "id" de la respuesta en ID. La respuesta trae X-Correlation-Id.
curl -i -X POST $U/api/v1/reservations $ANA $JSON -H Idempotency-Key:ana-1 -d '{"resourceId":"5a1e0000-0000-4000-8000-000000000010"}'
ID=<id de la respuesta>

# Ana repite la petición con la misma clave: 201 con la misma reserva, sin crear otra.
curl -X POST $U/api/v1/reservations $ANA $JSON -H Idempotency-Key:ana-1 -d '{"resourceId":"5a1e0000-0000-4000-8000-000000000010"}'

# La misma clave para otro recurso: 409 IDEMPOTENCY_KEY_CONFLICT. Sin clave: 400.
curl -X POST $U/api/v1/reservations $ANA $JSON -H Idempotency-Key:ana-1 -d '{"resourceId":"5a1e0000-0000-4000-8000-000000000011"}'
curl -X POST $U/api/v1/reservations $ANA $JSON -d '{"resourceId":"5a1e0000-0000-4000-8000-000000000011"}'

# Luis intenta el mismo recurso: 409 RESOURCE_UNAVAILABLE (doble reserva).
curl -X POST $U/api/v1/reservations $LUIS $JSON $KEY -d '{"resourceId":"5a1e0000-0000-4000-8000-000000000010"}'

# Luis intenta ver la reserva de Ana: 403.
curl $U/api/v1/reservations/$ID $LUIS

# Ana confirma (200), y confirmar otra vez da 409 INVALID_STATE.
curl -X POST $U/api/v1/reservations/$ID/confirm $ANA

# Ana cancela: 200. Después Luis ya puede reservar el recurso.
curl -X POST $U/api/v1/reservations/$ID/cancel $ANA

# Recurso no reservable (409) y Disponibilidad caída (503).
curl -X POST $U/api/v1/reservations $ANA $JSON $KEY -d '{"resourceId":"11111111-0000-4000-8000-000000000000"}'
curl -X POST $U/api/v1/reservations $ANA $JSON $KEY -d '{"resourceId":"99999999-0000-4000-8000-000000000000"}'

# Sin cabeceras: 401. Con -H X-Correlation-Id:<uuid> el error y la respuesta llevan esa correlación.
curl $U/api/v1/reservations

# Listado de Ana.
curl "$U/api/v1/reservations?status=CREATED&page=0&size=5" $ANA

# Expiración, como haría la Lambda. Crea una reserva, espera 20 s y llama:
curl -X POST $U/internal/v1/reservations/expire $SYSTEM
```

## Ver los eventos del outbox

```bash
docker exec $(docker ps -q --filter ancestor=postgres:latest | head -1) \
  psql -U test -d test -c "SELECT type, correlation_id, published_at, envelope FROM outbox ORDER BY occurred_at;"
```

Cada reserva creada deja `VehicleReserved`, cada cancelación `ReservationCancelled` y cada expiración
`ReservationExpired`. La columna `envelope` es el mensaje que se publicará, con el sobre común y el
payload ([contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md)). `published_at` sigue vacío
porque el relay a SNS aún no existe.

Los logs salen en JSON, una línea por evento, con `correlationId` cuando la petición la tiene.

## Relacionado

- [entorno-local.md](entorno-local.md)
- [spike-reservas-localstack.md](spike-reservas-localstack.md)
