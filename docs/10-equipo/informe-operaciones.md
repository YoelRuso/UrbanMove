---
tipo: equipo
estado: borrador
responsable: Oussama
---

# Informe: identidad y operaciones

Estado de la parte de Oussama a 30 de diciembre de 2026: qué está hecho, cómo se ha comprobado, qué falta y de quién
depende. El detalle de cada pieza está en su ficha.

## Resumen

Los cinco servicios, las dos Lambdas y la app funcionan juntos en local. Para completar los flujos con el resto del
sistema faltan cambios en Disponibilidad y el data mart de demanda.

| Pieza | Qué hace | Pruebas |
|---|---|---|
| [Identidad](../02-servicios/identidad.md) | Registro, sesión con JWT, roles y clave pública | 43 |
| [Adquisiciones](../02-servicios/adquisiciones.md) | Registra compras y publica `VehiclePurchased` | 29 |
| [Mantenimiento](../02-servicios/ordenes-de-mantenimiento.md) | De la retirada a la vuelta al servicio | 63 |
| [Recolocación](../02-servicios/ordenes-de-recolocacion.md) | Órdenes a mano o por demanda | 53 |
| [Incidencias](../02-servicios/incidencias.md) | Averías que abren una orden solas | 37 |
| [Lambda de detección](../04-lambdas/deteccion-de-mantenimiento.md) | Batería baja, uso excesivo y averías | 20 |
| [Lambda de recolocación](../04-lambdas/recolocacion.md) | Zonas con más demanda que recursos | 18 |
| App de mantenimiento (`src/apps/mantenimiento`) | Órdenes, incidencias y compras | 14 |

## Orden de fusión

Un pull request por pieza, todos hacia `develop` y con *squash*:

1. [#34](https://github.com/YoelRuso/UrbanMove/pull/34) `feat/contratos-operaciones` y [#44](https://github.com/YoelRuso/UrbanMove/pull/44), de Joel. El 34 trae los
   esquemas que usan los demás. Sin el 44, Disponibilidad rechaza el token y no se puede retirar nada.
2. En cualquier orden:
   - [#36](https://github.com/YoelRuso/UrbanMove/pull/36) `feat/adquisiciones`
   - [#37](https://github.com/YoelRuso/UrbanMove/pull/37) `feat/mantenimiento`
   - [#38](https://github.com/YoelRuso/UrbanMove/pull/38) `feat/recolocacion`
   - [#39](https://github.com/YoelRuso/UrbanMove/pull/39) `feat/incidencias`
   - [#40](https://github.com/YoelRuso/UrbanMove/pull/40) `feat/lambdas-operaciones`
   - [#41](https://github.com/YoelRuso/UrbanMove/pull/41) `feat/app-mantenimiento`
3. [#42](https://github.com/YoelRuso/UrbanMove/pull/42) `feat/entorno-operaciones`: el último, porque arranca todo lo anterior.

[#35](https://github.com/YoelRuso/UrbanMove/pull/35) `feat/identidad` se fusionó el 29 de diciembre.

## Qué se ha comprobado

- Todas las pruebas y el análisis estático de cada servicio, Lambda y app, en local y en el CI de GitHub.
- La [demostración local](../07-devops/probar-operaciones-en-local.md) completa: permisos, compra, avería, batería baja y
  recolocación, con las colas de errores vacías al terminar.
- Un vehículo en uso no se puede retirar, y tras cancelar su orden la detección vuelve a avisar.
- Con Mantenimiento parado, una avería esperó en la cola y su orden se abrió sola al volver.
- La app contra los servicios reales, hasta terminar una tarea. La devolución al servicio se comprobó por la API.

## Fallos que encontró la revisión

Una revisión independiente señaló doce puntos. Diez se han corregido en código o configuración:

| Fallo | Corrección |
|---|---|
| Una recarga que llegaba tarde borraba viajes posteriores | La detección guarda hechos con fecha, no contadores |
| Un aviso lento podía silenciar el ciclo siguiente | Cada aviso queda ligado a su vuelta al servicio |
| Un viaje repetido podía avisar otra vez | Solo se avisa si hubo uso después de la vuelta |
| Dos cambios de rol simultáneos sumaban permisos | Se bloquea el usuario mientras se cambian |
| Una reasignación podía pisar a otra | Se exige el responsable que se leyó |
| Repetir un alta devolvía la orden ya avanzada | Se devuelve la original |
| Reintentar en la app podía duplicar una compra | La clave solo cambia si cambian los datos |
| Dos ventanas de demanda compartían identificador | Incluye también el fin de la ventana |
| Las Lambdas no podían escribir registros en AWS | Tienen ese permiso |
| Los servicios locales eran visibles desde la red | Los puertos se abren solo en el equipo |

Los otros dos no cambian código:

- **Fichero de demanda sobrescrito:** se perdería la ventana anterior. Queda como norma escribir uno por ventana.
- **Mantenimiento no valida el esquema completo:** es a propósito. Lee solo lo que usa y rechaza lo que no entiende.

## Cambios tras la revisión de Joel

El 29 de diciembre Joel pidió cambios en el [#34](https://github.com/YoelRuso/UrbanMove/pull/34), que afectan a los demás:

- **Retirar pregunta antes a Disponibilidad.** Si el recurso está reservado o en uso, 409; si no responde, 503. Antes se
  podía dejar sin vehículo a quien lo había reservado.
- **`MaintenanceOrderCancelled`.** Sin él, un recurso con batería baja se quedaba bloqueado al cancelar su orden.
- **La orden guarda la incidencia que la abrió** (`incidentId`).
- **Repetir una `Idempotency-Key` con otros datos da 409** en los cuatro servicios. Antes devolvía el resultado anterior.
- **Los servicios siguen validando tokens si Identidad cae**, con la última clave pública leída.

## Decisiones tomadas

- Los estados y las reglas de las órdenes de mantenimiento y de recolocación.
- La batería se estima a 1 % por minuto de viaje, con aviso al 20 %. La revisión se pide a los 50 viajes.
- Una avería reportada abre una orden de mantenimiento sin que nadie la apruebe.
- Se han hecho también Adquisiciones e Incidencias, que eran opcionales.

## Qué falta y de quién depende

El detalle está en [propuesta-operaciones.md](propuesta-operaciones.md).

| Quién | Qué | Mientras tanto |
|---|---|---|
| Joel | Que Disponibilidad reaccione a la retirada, la vuelta, la cancelación y la recolocación | **Un vehículo retirado se puede reservar** |
| Joel | Fusionar [#44](https://github.com/YoelRuso/UrbanMove/pull/44), que valida los tokens en sus servicios | **No se puede retirar ningún recurso** |
| Sergio | Confirmar que las Lambdas publican `VehicleBatteryLow` y `DemandHotspotDetected`. Joel está de acuerdo | Los esquemas lo dan por no confirmado |
| Sergio | Generar el data mart de demanda | La recolocación se prueba con datos de ejemplo |
| El grupo | Aprobar los eventos nuevos y las fechas de entrega y defensa | Los contratos son una propuesta |

## Limitaciones conocidas

- Entre la consulta a Disponibilidad y la retirada, alguien puede reservar el recurso. Falta decidir qué evento gana.
- La batería es una estimación: no hay Telemetría. También se aplica a las bicicletas.
- La sesión dura 15 minutos y no se renueva. Un cambio de rol se nota al volver a entrar.
- Terminar una orden no resuelve la incidencia que la abrió.
- Con una orden activa, otra necesidad del mismo recurso no abre una segunda.
- El outbox no borra lo ya publicado, así que la tabla crece.
- Las zonas de la app son provisionales mientras no exista Catálogo de zonas.

## Sin comprobar

- Nada se ha desplegado en AWS. LocalStack no comprueba los permisos de IAM como AWS.
- No se ha probado junto a Reservas y Viajes: los viajes se simulan publicando su evento. Con Disponibilidad, sí.

## Preguntas probables en la defensa

- **¿Por qué un outbox?** Guardar el cambio y publicar el evento son dos sistemas. Si falla el segundo, el evento sigue
  en la base y se reintenta.
- **¿Y si un evento llega dos veces?** Se guarda su `eventId` en la misma transacción y el segundo se descarta.
- **¿Y si llega desordenado?** La detección calcula con la fecha de los hechos, no con la de llegada.
- **¿Cómo confía un servicio en un token sin llamar a Identidad?** Verifica la firma con su clave pública.
- **¿Por qué retirar llama a Disponibilidad y no usa un evento?** Hace falta la respuesta antes de decidir, y es ella quien
  sabe el estado. Si no contesta no se retira: es preferible esperar a dejar a alguien sin su reserva.
- **¿Qué pasa si dos operarios tocan la misma orden?** El segundo recibe un 409 y la app recarga la orden.
