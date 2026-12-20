# Migración de API v1 a v2 (`GTM-INT-005`)

Estado: **guía preparada; fecha de retirada de v1 sin definir**. v1 sigue
disponible. Retirarla requiere aprobación del propietario y una release
incompatible.

## Consumidores conocidos

`gtm-frontend` usa solo `/api/v2` (sin referencias a `/api/v1` en `src`, `e2e`
ni `scripts`, comprobado el 2026-12-19). v1 se publicó en releases 1.x, así que
pueden existir consumidores externos no identificados.

## Autenticación

| v1 (Bearer) | v2 (cookies + CSRF) |
|---|---|
| `POST /api/v1/auth/registro` | `POST /api/v2/auth/registro` |
| `POST /api/v1/auth/login` | `POST /api/v2/auth/login` |
| `POST /api/v1/auth/oauth/login` | `GET /api/v2/auth/oauth/{provider}/start` y `POST .../callback` |
| `POST /api/v1/auth/refresh` | `POST /api/v2/auth/refresh` |
| `POST /api/v1/auth/logout` | `POST /api/v2/auth/logout` |
| `POST /api/v1/auth/validar` | `GET /api/v2/auth/sesion` |

Cambios que debe hacer el cliente:

1. Enviar las peticiones con credenciales (`credentials: "include"`); las
   respuestas ya no devuelven tokens en el cuerpo.
2. Obtener el token con `GET /api/v2/auth/csrf` y enviarlo en `X-XSRF-TOKEN` en
   cada escritura.
3. Ante un 401, llamar una sola vez a `/api/v2/auth/refresh` y reintentar. Cada
   refresh rota el token; reutilizar uno revocado cierra todas las sesiones.
4. Dejar de guardar tokens en el almacenamiento del navegador.

## Recursos

`tareas`, `subtareas`, `etiquetas`, `adjuntos` y `usuarios` comparten
controlador: basta cambiar el prefijo `/api/v1` por `/api/v2`. Recordatorios,
sesiones, recuperación, eliminación de cuenta y salud de administración solo
existen en v2.

Los detalles de errores, fechas UTC, `PATCH` parcial y control de versión están
en el [contrato v2](./v2-contract.md).

## Retirada de v1

1. Fijar la fecha de retirada y el plazo de aviso (propietario).
2. Anunciarlo en el README y en las notas de release.
3. Emitir las cabeceras `Deprecation` y `Sunset` en `/api/v1/**`, con prueba.
4. Cumplido el plazo, retirar v1 en una release mayor y eliminar la exención de
   CSRF de `/api/v1/**` en `SecurityConfig`.
