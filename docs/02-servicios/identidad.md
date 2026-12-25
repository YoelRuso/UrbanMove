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

Credenciales, sesiones, tokens y roles (usuario final, mantenimiento, administración).

Usuarios con contraseña guardada con hash y sus roles: `USER`, `MAINTENANCE`, `ADMIN` y `SYSTEM`
(llamadas internas). Además, la clave de firma de los tokens.

> PENDIENTE: definir el modelo de datos.

## 4. API

Registro, inicio de sesión, clave pública (`/.well-known/jwks.json`) y asignación de roles. Endpoints
en [apis-de-servicios.md](apis-de-servicios.md#identidad). No hay endpoint de validación: cada
servicio valida el token por su cuenta.

## 5. Eventos que publica

`UserRegistered`, que consume [Perfiles de usuario](perfiles-de-usuario.md) para crear el perfil.
Payload en [contratos-de-eventos.md](../03-eventos/contratos-de-eventos.md).

## 6. Eventos que consume

Ninguno.

## 7. Dependencias de otros servicios

Ninguna. Los demás servicios validan el JWT con la clave pública, sin llamar a Identidad en cada
petición. Al registrar no llama a Perfiles: le llega `UserRegistered` por el bus.

## 8. Almacenamiento

PostgreSQL, con una base de datos propia ([acuerdos.md](../10-equipo/acuerdos.md)).

## 9. Decisiones y notas

- Los "roles separados para usuarios y mantenimiento" figuran también como ampliación valorable
  (§15), aunque la responsabilidad de §4.1 ya pide separar los tres tipos de usuario.

- Autenticación propia con JWT firmado con RS256. El token lleva `sub` (el `userId`), `roles`, `iss`
  y `exp` (15 minutos) y viaja en `Authorization: Bearer`. Acordado el 4 de diciembre de 2026
  ([ADR 0004](../08-adr/0004-autenticacion-con-jwt-propio.md),
  [estandares-transversales.md](../06-estandares/estandares-transversales.md)).

## 10. Relacionado

- [perfiles-de-usuario.md](perfiles-de-usuario.md)
- [apps-cliente.md](../01-arquitectura/apps-cliente.md)
- [flujo-usuario.md](../09-flujos/flujo-usuario.md)
