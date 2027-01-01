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
reenvía las rutas de la API a los puertos 8081, 8082 y 8083.

## Recorrido

1. Entrar como Ana y reservar un vehículo.
2. En «Mi reserva», confirmar (opcional) e iniciar el viaje.
3. En «Mi viaje», elegir «Zona peatonal (sin aparcamiento)»: la app debe rechazarlo.
4. Elegir otra zona y finalizar: aparecen la duración y el coste preliminar.
5. En «Mi actividad», el viaje y la reserva usada.

Probado así el 13 de diciembre de 2026, sin la Lambda de expiración como parte de la prueba.

## Comprobaciones automáticas

```bash
npm run lint
npm test
npm run build
```

Las pruebas sustituyen a los servicios por respuestas falsas: no necesitan nada en marcha.

## Relacionado

- [apps-cliente.md](../01-arquitectura/apps-cliente.md)
