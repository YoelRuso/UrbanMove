# UrbanMove · Mantenimiento y operaciones

App web para el equipo de la calle y del taller: órdenes de mantenimiento, incidencias, recolocación y compras.

```bash
npm ci
npm run dev
```

Con Node.js 24 o posterior. Se abre en http://localhost:5174, siempre en ese puerto porque es el que los servicios
permiten por CORS. Hace falta una cuenta con rol `MAINTENANCE` o `ADMIN`. Para levantar los servicios:
[probar-operaciones-en-local.md](../../../docs/07-devops/probar-operaciones-en-local.md).

## Servicios

Puedes definir estas variables en el entorno antes de arrancar o compilar. Las URL base no incluyen `/api/v1`.

| Variable | Valor predeterminado |
| --- | --- |
| `VITE_IDENTIDAD_URL` | http://localhost:8086 |
| `VITE_MANTENIMIENTO_URL` | http://localhost:8088 |
| `VITE_RECOLOCACION_URL` | http://localhost:8089 |
| `VITE_INCIDENCIAS_URL` | http://localhost:8090 |
| `VITE_ADQUISICIONES_URL` | http://localhost:8087 |

Las zonas Centro y Universidad son provisionales y están en `src/zones.ts`.

## Comprobaciones

- `npm run lint` comprueba el código.
- `npm test` ejecuta Vitest en jsdom con peticiones simuladas.
- `npm run build` comprueba los tipos y genera la aplicación en `dist/`.
