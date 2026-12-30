---
tipo: proyecto
estado: borrador
responsable: PENDIENTE
---

# Aplicaciones cliente (§3)

Hay al menos tres interfaces diferenciadas. No hace falta una interfaz gráfica sofisticada:
valen apps web sencillas, APIs documentadas, colecciones de peticiones o clientes CLI. Lo
importante es que las responsabilidades estén separadas y que el dashboard muestre
información agregada real del sistema.

La columna "Servicio responsable" se deduce de las responsabilidades de §4.1. Los endpoints
concretos se definen en cada ficha.

## 1. App de usuarios finales (§3.1)

| Funcionalidad | Servicio responsable (§4.1) |
|---|---|
| Registrar o consultar un usuario | [Identidad](../02-servicios/identidad.md), [Perfiles de usuario](../02-servicios/perfiles-de-usuario.md) |
| Ver bicicletas o patinetes disponibles por zona | [Disponibilidad](../02-servicios/disponibilidad.md), [Catálogo de zonas](../02-servicios/catalogo-de-zonas.md) |
| Crear, confirmar o cancelar una reserva | [Reservas](../02-servicios/reservas.md) |
| Iniciar el uso de un recurso reservado o disponible | [Viajes](../02-servicios/viajes.md) |
| Finalizar el viaje indicando zona de destino | [Viajes](../02-servicios/viajes.md) |
| Consultar el historial personal de reservas y viajes | [Historial](../02-servicios/historial.md) |

**Estado (29 de diciembre de 2026):** primera versión en
[`src/apps/usuarios`](../../src/apps/usuarios) (React, TypeScript y Vite). Permite registrarse,
iniciar sesión, ver los vehículos libres, reservar, confirmar, cancelar, iniciar y finalizar el viaje, y listar las reservas y viajes
propios. Usa las APIs de Identidad, Disponibilidad, Reservas y Viajes. Cómo probarla:
[probar-app-usuarios-en-local.md](../07-devops/probar-app-usuarios-en-local.md).

Comparte colores, tipografía y piezas con la app de mantenimiento, para que se vean como un solo producto,
pero se diseña primero para el móvil: las secciones van abajo, la reserva tiene cuenta atrás y el viaje,
cronómetro. Sigue el modo claro u oscuro del sistema.

En «Vehículos» se puede abrir un mapa (Leaflet con OpenStreetMap) con las bicicletas y los patinetes
libres de cada zona. No sitúa cada vehículo: Disponibilidad solo conoce su zona. La posición de las zonas
es aproximada y está en `src/data/zones.ts` hasta que exista Catálogo de zonas. El fondo del mapa
necesita internet; sin él, siguen los recuentos y la lista.

La sesión dura lo que el token, 15 minutos, y se guarda en `sessionStorage`: aguanta una recarga y se
pierde al cerrar la pestaña. Al caducar, la app pide la contraseña y vuelve a la pantalla donde estaba;
el viaje en curso no se ve afectado.

Falta:

- Historial: la pantalla «Mi actividad» lee de Reservas y Viajes hasta que exista Historial.
- Zonas: la lista es fija en la app hasta que exista Catálogo de zonas.
- Dirección de cada servicio fuera de local: hoy usa rutas relativas y el proxy de Vite.

## 2. App de mantenimiento y operaciones (§3.2)

| Funcionalidad | Servicio responsable (§4.1) |
|---|---|
| Consultar recursos con batería baja, avería o uso anómalo | [Batería y telemetría](../02-servicios/bateria-y-telemetria.md), [Incidencias](../02-servicios/incidencias.md) |
| Retirar un recurso de disponibilidad pública | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) |
| Registrar tareas de recarga, reparación o revisión | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) |
| Volver a poner un recurso en servicio | [Órdenes de mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) |
| Registrar la compra o incorporación de nuevos recursos | [Adquisiciones](../02-servicios/adquisiciones.md) |
| Consultar órdenes de recolocación generadas por el sistema | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) |
| Marcar una orden de recolocación como asignada, en curso o completada | [Órdenes de recolocación](../02-servicios/ordenes-de-recolocacion.md) |

## 3. Dashboard operativo (§3.3)

Permite consultar el estado global del sistema y apoyar decisiones operacionales. Se alimenta
de eventos, data marts, métricas de los microservicios o una combinación justificada de estas
fuentes. Como mínimo muestra:

| Indicador | Fuente |
|---|---|
| Recursos disponibles, reservados, en uso, en carga, en reparación y retirados | PENDIENTE |
| Reservas y viajes por franja horaria, zona y tipo de recurso | PENDIENTE |
| Zonas con déficit o exceso de bicicletas y patinetes | PENDIENTE |
| Órdenes de mantenimiento y recolocación abiertas, en curso y completadas | PENDIENTE |
| Salud del sistema: servicios activos, errores recientes o eventos fallidos | PENDIENTE |

Lo alimenta principalmente [Analítica operacional](../02-servicios/analitica-operacional.md),
o se justifica qué indicadores se calculan en otro componente (§4.1). Debe actualizarse
durante la demostración (§10).

## Decisiones

**Acordado** ([acuerdos.md](../10-equipo/acuerdos.md)): las tres interfaces son apps web React separadas,
creadas con Vite. Los responsables están en [reparto.md](../10-equipo/reparto.md).

En el sprint 1 se hacen versiones muy básicas para comprobar que todo funciona. En el sprint 3
se completan y se cuida el diseño (ver [acuerdos.md](../10-equipo/acuerdos.md)).

**Abierto:**

> PENDIENTE: decidir la fuente de cada indicador del dashboard (eventos, data marts, métricas o combinación) y justificarla.

**Acordado el 4 de diciembre de 2026** ([estandares-transversales.md](../06-estandares/estandares-transversales.md)):

- Las tres apps inician sesión en [Identidad](../02-servicios/identidad.md) y envían el JWT en
  `Authorization: Bearer`. Los roles (`USER`, `MAINTENANCE`, `ADMIN`) los comprueba cada servicio
  ([ADR 0004](../08-adr/0004-autenticacion-con-jwt-propio.md)).
- Sin gateway ni BFF en la versión 1: las apps llaman directamente a cada servicio, con CORS para el
  origen de la app.

> PENDIENTE: decidir qué rol necesita cada app (p. ej. si el dashboard usa `ADMIN` o uno propio).

## Relacionado

- [vision-general.md](vision-general.md)
- [09-flujos](../09-flujos/flujo-usuario.md)
