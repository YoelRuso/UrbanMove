---
tipo: devops
estado: borrador
responsable: Joel
---

# Probar la app de usuarios en local

Hace falta Node 24 y el sistema del flujo de usuario en marcha: LocalStack, la Zonas falsa,
Disponibilidad, Reservas y Viajes, como en
[probar-flujo-usuario-en-local.md](probar-flujo-usuario-en-local.md) (apartados «Preparar» y
«Arrancar»). Si Disponibilidad no encuentra Docker al arrancar los tres servicios a la vez, se
arranca de nuevo.

Además hace falta [Identidad](../02-servicios/identidad.md), en otra terminal:

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test
cd src/services/identidad
./mvnw spring-boot:test-run -Dspring-boot.run.arguments="--urbanmove.outbox.relay.enabled=false"
```

Sin `IDENTIDAD_JWT_PRIVATE_KEY` genera una clave al arrancar: si se reinicia, hay que volver a entrar.

Desde la raíz, con Git Bash:

```bash
python src/apps/usuarios/dev/seed_resources.py
```

```bash
cd src/apps/usuarios
npm ci
npm run dev
```

Se abre la dirección que indica Vite (normalmente `http://localhost:5173`). El proxy de Vite
reenvía las rutas de la API a los puertos 8081, 8082, 8083 y 8086.

## Recorrido

1. Crear una cuenta (se entra directamente) y reservar un vehículo.
2. En «Mi reserva», confirmar (opcional) e iniciar el viaje.
3. En «Mi viaje», elegir «Zona peatonal (sin aparcamiento)»: la app debe rechazarlo.
4. Elegir otra zona y finalizar: aparecen la duración y el coste preliminar.
5. En «Mi actividad», el viaje y la reserva usada.

Para ver cómo caduca la sesión sin esperar 15 minutos, se arranca Identidad añadiendo
`--identidad.jwt.ttl=45s` a los argumentos: la app pide la contraseña y vuelve a la misma pantalla.

Probado el 29 de diciembre de 2026 con Chromium, Identidad, Reservas, Viajes y Disponibilidad reales:
registro, errores de acceso, reserva, viaje y sesión caducada a mitad del viaje. En esa prueba no estaba
el bus de eventos; el recorrido con LocalStack se probó el 13 de diciembre, antes de tener login.

## Comprobaciones automáticas

```bash
npm run lint
npm test
npm run build
```

Las pruebas sustituyen a los servicios por respuestas falsas: no necesitan nada en marcha.

## Relacionado

- [apps-cliente.md](../01-arquitectura/apps-cliente.md)
