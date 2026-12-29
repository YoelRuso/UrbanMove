---
tipo: servicio
estado: borrador
responsable: Oussama
---

# Identidad

| Obligatorio para aprobar (§14) | Fusión prohibida (§4.1) |
|---|---|
| Sí | No |

## 1. Responsabilidad

Gestiona autenticación, sesiones, tokens y roles básicos. Debe separar usuarios finales,
mantenimiento y administración.

## 2. Qué NO hace

- No gestiona datos de usuario, preferencias ni baja lógica: eso es de
  [Perfiles de usuario](perfiles-de-usuario.md), que a su vez no emite tokens ni controla
  sesiones.

## 3. Datos de los que es dueño

Cuentas (`id`, correo, contraseña con hash BCrypt, estado `ACTIVE` o `DISABLED` y fecha de alta), sus roles
(`USER`, `MAINTENANCE`, `ADMIN`; una cuenta puede tener varios) y la clave de firma de los tokens.
`SYSTEM` es solo para llamadas internas: ninguna cuenta puede tenerlo. No hay sesiones en el servidor: el
token se basta solo y caduca a los 15 minutos.

## 4. API

Registro, inicio de sesión, clave pública (`/.well-known/jwks.json`) y asignación de roles. Endpoints
en [apis-de-servicios.md](apis-de-servicios.md#identidad). No hay endpoint de validación: cada
servicio valida el token por su cuenta.

Implementado según [identidad.openapi.yaml](../../src/contracts/api/identidad.openapi.yaml). Detalles que el
contrato deja al servicio:

- `GET /api/v1/auth/me` devuelve la propia cuenta (`userId`, `email`, `roles`) para que las apps sepan quién
  ha entrado.
- Contraseña de 8 caracteres como mínimo y 72 bytes como máximo (el límite de BCrypt): 400 `WEAK_PASSWORD`.
  Correo repetido, sin distinguir mayúsculas: 409 `EMAIL_ALREADY_REGISTERED`.
- Un correo que no existe y una contraseña incorrecta dan la misma respuesta (401 `INVALID_CREDENTIALS`) y
  tardan lo mismo, para no revelar qué cuentas existen.
- Asignar roles sustituye los anteriores. Pedir `SYSTEM` da 400 `ROLE_NOT_ASSIGNABLE`. El cambio se nota en
  el siguiente token: uno ya emitido vale hasta que caduca.
- El primer administrador se crea al arrancar con `IDENTIDAD_BOOTSTRAP_ADMIN_EMAIL` y
  `IDENTIDAD_BOOTSTRAP_ADMIN_PASSWORD`. Sin esas variables no se crea ninguno.

## 5. Eventos que publica

`UserRegistered`, que consume [Perfiles de usuario](perfiles-de-usuario.md) para crear el perfil.
Payload en [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md).

Implementado con outbox, como [Viajes](viajes.md): la cuenta y su evento se guardan en la misma transacción
y `OutboxRelay` lo publica cada segundo en `urbanmove-identidad-events` (`IDENTITY_TOPIC_ARN`). No lleva el
correo ni ningún otro dato personal.

## 6. Eventos que consume

Ninguno.

## 7. Dependencias de otros servicios

Ninguna. Los demás servicios validan el JWT con la clave pública, sin llamar a Identidad en cada
petición. Al registrar no llama a Perfiles: le llega `UserRegistered` por el bus.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)): tablas `users`,
`user_role` y `outbox`, creadas con Flyway. Usa JPA; los demás servicios usan JDBC.

## 9. Decisiones y notas

- Los "roles separados para usuarios y mantenimiento" figuran también como ampliación valorable
  (§15), aunque la responsabilidad de §4.1 ya pide separar los tres tipos de usuario.

- Autenticación propia con JWT firmado con RS256. El token lleva `sub` (el `userId`), `roles`, `iss`
  y `exp` (15 minutos) y viaja en `Authorization: Bearer`. Acordado el 4 de diciembre de 2026
  ([ADR 0004](../08-adr/0004-autenticacion-con-jwt-propio.md),
  [estandares-transversales.md](../06-estandares/estandares-transversales.md)).
- La clave privada (PEM PKCS#8) llega por `IDENTIDAD_JWT_PRIVATE_KEY`. Sin ella se genera una temporal al
  arrancar, solo para desarrollo: los tokens dejan de valer al reiniciar. Con varias réplicas, todas
  necesitan la misma clave.
- CORS para las apps con `CORS_ALLOWED_ORIGINS`.
- Falta: cómo obtiene una Lambda un token `SYSTEM` (decisión del grupo, en
  [apis-de-servicios.md](apis-de-servicios.md#abierto)), limitar los intentos de inicio de sesión y borrar
  las filas publicadas del outbox.

## 10. Relacionado

- [perfiles-de-usuario.md](perfiles-de-usuario.md)
- [apps-cliente.md](../01-arquitectura/apps-cliente.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
