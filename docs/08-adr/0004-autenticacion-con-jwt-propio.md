---
tipo: adr
estado: revisado
responsable: Joel
---

# ADR 0004: Autenticación con JWT propio de Identidad

- **Estado:** aceptado (4 de diciembre de 2026)
- **Fecha:** 2026-12-04
- **Autores:** Joel

## Problema

Todas las apps y todos los servicios necesitan saber quién hace cada petición y con qué rol. El
enunciado pide un servicio de identidad y autenticación. Hay que decidir quién emite las credenciales
y cómo las valida cada servicio sin que la autenticación se convierta en un punto único de fallo.

## Alternativas

1. **Identidad propia con JWT firmado y validación local**: Identidad emite el token y cada servicio
   lo valida con la clave pública.
   - Ventajas: no depende de AWS ni de LocalStack. Identidad sigue siendo el servicio que pide el
     enunciado. Ningún servicio llama a Identidad en cada petición.
   - Inconvenientes: hay que guardar las contraseñas con hash y gestionar la clave de firma. Un token
     no se puede revocar antes de que caduque.
2. **Amazon Cognito**: servicio gestionado de AWS.
   - Ventajas: no hay que programar el registro ni el inicio de sesión.
   - Inconvenientes: sin comprobar su soporte en LocalStack ni en AWS Academy. Dejaría casi vacío el
     servicio Identidad.
3. **Validar cada token llamando a Identidad**.
   - Ventajas: permite revocar al instante.
   - Inconvenientes: Identidad queda en el camino de todas las peticiones.

## Decisión

La alternativa 1. Identidad firma con RS256 y publica la clave pública en `/.well-known/jwks.json`.
El token viaja en `Authorization: Bearer`, lleva `sub`, `roles`, `iss` y `exp` (15 minutos), y los
roles son `USER`, `MAINTENANCE`, `ADMIN` y `SYSTEM`. Motivo principal: los servicios siguen
funcionando aunque Identidad caiga, y no depende de un servicio sin comprobar en LocalStack.

## Consecuencias

- Positivas: autenticación sin llamadas síncronas a Identidad. Funciona igual en local y en AWS.
- Negativas o riesgos: la revocación espera a que caduque el token (15 minutos). Falta decidir cómo
  obtiene la Lambda de expiración su token `SYSTEM`. El perfil `local`, que acepta las cabeceras
  `X-User-Id` y `X-Roles`, no debe activarse fuera de local.
- Ficheros del vault afectados:
  - [estandares-transversales.md](../06-estandares/estandares-transversales.md)
  - [identidad.md](../02-servicios/identidad.md)
  - [apis-de-servicios.md](../02-servicios/apis-de-servicios.md)
  - [apps-cliente.md](../01-arquitectura/apps-cliente.md)
