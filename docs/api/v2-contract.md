# GTM API v2 — Contrato de integración

Fecha: 2026-12-14. Estado: implementación inicial verificada; v1 permanece
disponible durante la ventana de migración.

## Sesión web

La API web v2 usa cookies HttpOnly administradas por Spring Security. El cuerpo
JSON nunca contiene tokens de acceso ni refresh.

| Método | Ruta | Autenticación | Resultado |
|---|---|---|---|
| POST | `/api/v2/auth/registro` | Pública + Turnstile + CSRF | 201 `ApiResponse<UsuarioDto>` |
| POST | `/api/v2/auth/login` | Pública + CSRF | 200 `UsuarioDto`; crea cookies |
| GET | `/api/v2/auth/oauth/{provider}/start` | Pública (Google/GitHub configurados) | 200 `{provider, authorizationUrl}` con PKCE S256 y state; cookie HttpOnly `gtm_oauth_state` |
| POST | `/api/v2/auth/oauth/{provider}/link/start` | Cookie/CSRF + rol USER | 200 URL de autorización para vincular el proveedor a la cuenta actual; cookie de binding |
| POST | `/api/v2/auth/oauth/{provider}/callback` | Pública + CSRF + cookie de binding (+ sesión si es vinculación) | 200 `UsuarioDto`; valida state/KPKE, crea o vincula identidad y emite cookies de sesión v2 |
| GET | `/api/v2/auth/identidades` | Cookie + rol USER | 200 lista de proveedores vinculados a la cuenta (`GOOGLE`, `GITHUB`), sin identificadores externos |
| DELETE | `/api/v2/auth/identidades/{provider}` | Cookie/CSRF | 200; desvincula el proveedor de la cuenta propia; 404 si no estaba vinculado |
| GET | `/api/v2/auth/sesion` | Cookie de sesión | 200 `UsuarioDto` o 401 |
| POST | `/api/v2/auth/refresh` | Cookie refresh + CSRF | 200 `UsuarioDto`; rota refresh |
| POST | `/api/v2/auth/logout` | Pública + CSRF | 200; revoca refresh y limpia cookies |
| GET | `/api/v2/auth/csrf` | Pública | 200 `{headerName, token}` y cookie `XSRF-TOKEN` |
| POST | `/api/v2/auth/recuperacion` | Pública + CSRF | 200 genérico; envía enlace de un solo uso si la cuenta existe |
| POST | `/api/v2/auth/restablecer` | Pública + CSRF | 200; valida token vigente, cambia contraseña, revoca sesiones y desvincula los proveedores OAuth |
| POST | `/api/v2/auth/cuenta/eliminar` | Cookie/CSRF + contraseña actual | 200; elimina cuenta, datos, adjuntos y cookies |
| GET | `/api/v2/auth/sesiones` | Cookie de sesión | 200 lista de sesiones activas (`id`, `creadaEn`, `expiraEn`, `actual`) |
| DELETE | `/api/v2/auth/sesiones` | Cookie/CSRF | 200; revoca todas las sesiones activas y limpia cookies |
| DELETE | `/api/v2/auth/sesiones/{id}` | Cookie/CSRF | 200; revoca una sesión propia; 404 si no existe o es ajena |

Cookies:

- `gtm_session`: JWT de acceso, `HttpOnly`, `SameSite` configurable (`Lax` por defecto), `Secure` configurable (`COOKIE_SECURE=true` en HTTPS), `Path=/`.
- `gtm_refresh`: token opaco de 256 bits, `HttpOnly`, `SameSite` configurable, `Path=/api/v2/auth`.
- `gtm_device`: marca firmada del navegador conocido, 180 días, `HttpOnly`, `Path=/api/v2/auth`. No da acceso ([ADR-0013](../adr/0013-navegadores-conocidos.md)).
- `XSRF-TOKEN`: cookie CSRF legible por el SPA; las escrituras deben enviar el mismo valor en `X-XSRF-TOKEN`.

Reglas de sesión:

- [ADR-0011](../adr/0011-sesiones-web.md): acceso de hasta 15 minutos; renovación hasta 14 días desde la última emisión, con límite absoluto de 30 días desde el login. Al abrir la undécima sesión web se revoca la más antigua. `creadaEn` conserva el inicio y `expiraEn` indica el vencimiento efectivo.
- El refresh se persiste solo como hash SHA-256; cada uso rota el token y revoca el anterior.
- Reutilizar un refresh ya rotado y no caducado invalida todos los refresh del usuario; uno de una sesión cerrada solo recibe `401`. Un JWT ya emitido puede seguir siendo válido hasta su vencimiento.
- Los tokens de recuperación son aleatorios, se guardan como hash SHA-256, caducan a los 30 minutos por defecto y son de un solo uso; nunca se registran en logs.
- El frontend usa `credentials: "include"` y reintenta una sola vez tras 401 mediante `/auth/refresh`.
- El acceso v1 continúa usando `Authorization: Bearer`.
- Cambiar la contraseña (`PATCH /api/v2/usuarios/cambiar-password`) revoca todas las sesiones activas y los tokens de recuperación vigentes, y limpia las cookies del cliente.
- `PUT /api/v2/usuarios/perfil` valida que `zonaHoraria` sea una zona IANA existente.
- OAuth v2 lo gestiona el servidor: genera state aleatorio (hash SHA-256 en BD, caducidad 10 min, consumo atómico de un solo uso), binding de navegador en cookie HttpOnly, PKCE S256 y redirect URI exclusivamente desde configuración. El callback exige `code` y `state`, comprueba proveedor y binding, y usa el `code_verifier` guardado en servidor.
- Solo se aceptan correos verificados del proveedor. La identidad externa se guarda en `identidades_oauth` con unicidad `(provider, provider_subject)` y `(usuario_id, provider)`; una colisión de correo con una cuenta local devuelve `409` sin vincular automáticamente. La vinculación a una cuenta existente solo ocurre desde una sesión autenticada mediante `/oauth/{provider}/link/start` + callback, que exige además el refresh activo de la cuenta. Al completar un callback, la sesión previa del navegador se revoca y la sustituye la nueva.

## Recursos v2

Las contraseñas nuevas admiten hasta 72 bytes UTF-8. El enlace de recuperación
es de un solo uso incluso ante solicitudes simultáneas. Las fechas deben quedar
entre los años 1000 y 9999 al convertir a UTC. Las consultas paginadas admiten
`page >= 0`, `size` de 1 a 100 y `page * size <= 2147483647`. El cupo de
tareas del día local se complementa con el doble del cupo en 24 horas móviles.

Los controladores exponen las mismas operaciones en `/api/v1/**` y `/api/v2/**`:

- `/api/v2/tareas` y `/api/v2/tareas/{id}`: GET paginado (`page`, `size` de 1 a 100, `sortBy` permitido, `direction` ASC/DESC, `estado`, `prioridad`, `etiquetaId`, `search`, `desde`, `hasta` combinables), POST, PUT/PATCH parcial y DELETE. Con `sortBy=fechaVencimiento`, las tareas sin fecha van al final en ambas direcciones; los empates se resuelven por `id`.
- PUT/PATCH distingue campos ausentes de `null` explícito: `descripcion: null` y `fechaVencimiento: null` limpian el valor; `etiquetasIds: []` limpia etiquetas; omitir un campo lo conserva.
- Las tareas incluyen `version` y usan bloqueo optimista: si dos ediciones concurrentes parten de la misma versión, la segunda recibe `409` sin sobrescribir silenciosamente.
- PUT/PATCH acepta `version` opcional (ADR-0009). Si se envía y no coincide con la versión vigente, la API responde `409` con `codigo: CONCURRENT_MODIFICATION` y no aplica cambios. La respuesta de una edición correcta devuelve la versión incrementada, que el cliente debe reenviar en la siguiente edición. Omitir `version` conserva el comportamiento anterior (última escritura gana fuera de transacciones simultáneas).
- `GET /api/v2/tareas/calendario?desde=ISO&hasta=ISO`: tareas con vencimiento en el rango (máximo 366 días), excluye canceladas y ordena por fecha ascendente; ambos extremos son obligatorios. Devuelve 1000 tareas como máximo.
- `GET /api/v2/tareas/proximas-vencer?dias=1..90`: excluye completadas y canceladas, por vencimiento ascendente y con 1000 tareas como máximo.
- `GET /api/v2/usuarios/perfil`, `PUT /api/v2/usuarios/perfil` (`nombreUsuario`, `zonaHoraria` IANA validada), `PATCH /api/v2/usuarios/cambiar-password`.
- `/api/v2/recordatorios`: `GET` lista los recordatorios propios (hasta 500 pendientes o notificados y los 50 cerrados más recientes); `GET /tarea/{tareaId}` y `POST /tarea/{tareaId}` (`programadoPara` futuro en UTC ISO-8601) operan sobre tareas propias abiertas; `PATCH /{id}/leer` marca leído un recordatorio notificado; `DELETE /{id}` elimina uno propio.
- `GET /api/v2/admin/health` (solo rol ADMIN): devuelve `status`, `checkedAt` y `components` con estados sanitizados; nunca expone detalles internos.
- El procesador de recordatorios se ejecuta periódicamente (`app.reminders.poll-interval-ms`), marca cada aviso una sola vez (`PENDIENTE → NOTIFICADO`) y cancela los de tareas completadas o canceladas. Los avisos son internos; no se envían correos.
- `/api/v2/etiquetas`, `/api/v2/subtareas`, `/api/v2/adjuntos`, `/api/v2/usuarios`.
- Las operaciones requieren rol `USER`; los recursos se filtran por propietario en el servicio.
- Adjuntos: solo tipos académicos permitidos (PDF, ofimática, texto/CSV, JPEG/PNG/WebP), validación de firma binaria y descarga únicamente mediante `/api/v2/adjuntos/{id}/descargar`.
  Las nuevas cargas admiten hasta 8 MB (8 000 000 bytes) por archivo y 8 MiB
  (8 388 608 bytes) por solicitud multipart completa. Superar cualquiera de estos
  límites devuelve HTTP 413. Los clientes que admitían 10 MB deben actualizar
  su validación antes del cambio de servidor. Las descargas existentes se conservan.

## Fechas y zonas horarias

Política global (`GTM-DB-004`, ADR-0007): todos los instantes persistidos y
transportados son UTC.

- Las respuestas JSON serializan fechas/hora como ISO-8601 UTC con sufijo `Z`
  (`2026-12-21T10:00:00Z`): `fechaVencimiento`, `createdAt`, `updatedAt`,
  `programadoPara`, `notificadoEn`, `leidoEn`, `creadaEn`, `expiraEn`,
  `checkedAt`, etc.
- Las entradas JSON aceptan `Z`, un offset explícito (por ejemplo
  `2026-12-21T19:00:00+09:00` se normaliza a `2026-12-21T10:00:00Z`) o un
  valor naive legado interpretado como UTC.
- `desde` y `hasta` en `/tareas` y `/tareas/calendario` aceptan ISO-8601 con
  `Z` u offset y se convierten a UTC antes de consultar.
- `zonaHoraria` del usuario es una preferencia IANA de presentación/entrada del
  frontend; no altera el almacenamiento UTC ni las consultas del backend.
- El frontend convierte los inputs locales del navegador a UTC al guardar y
  presenta las fechas en la zona local del usuario; las tareas se agrupan por
  día local en el calendario.

## Documento OpenAPI

`/v3/api-docs` (OpenAPI 3.1, Springdoc) es la fuente de verdad del contrato y
`gtm-frontend` genera sus tipos de transporte a partir de él. Por eso:

- Cada respuesta 2xx declara su payload real (`ApiResponseTareaDto`,
  `ApiResponseListEtiquetaDto`, `ApiResponsePageResponseTareaDto`...): las
  anotaciones `@ApiResponse` no fijan `content` en éxitos y Springdoc lo deduce
  del tipo de retorno.
- Los errores se documentan con el sobre `ApiResponse` (`success`, `codigo`,
  `message`, `errors`), que es lo que emite la API.
- En los DTO solo de respuesta, todas las propiedades son `required`, porque
  Jackson serializa también los nulos. Las que pueden ser `null` (por ejemplo
  `descripcion`, `fechaVencimiento`, `zonaHoraria`, `leidoEn`) declaran el tipo
  `["string", "null"]`. `EtiquetaDto` y `SubtareaDto` también son cuerpos de
  petición, así que su `id` es opcional.

`OpenApiContractIntegrationTest` falla si una respuesta v2 vuelve a quedar sin
tipo o si cambia la nulabilidad de los campos principales.

## Formato de respuesta

Éxito:

```json
{ "success": true, "data": {}, "message": "..." }
```

Error:

```json
{ "success": false, "codigo": "CONCURRENT_MODIFICATION", "message": "Descripción informativa", "errors": {} }
```

`codigo` es el identificador estable del error (ADR-0009) y es lo que deben
usar los clientes para decidir y traducir; `message` es informativo y puede
cambiar. Los códigos existentes no se renombran ni se reutilizan; añadir
códigos nuevos no es un cambio incompatible, por lo que los clientes deben
tratar un código desconocido según el estado HTTP. `codigo` está presente en
todos los errores: manejador global, limitador y rechazos de la cadena de
Spring Security (sesión ausente o inválida, CSRF y rol insuficiente). En
`/api/v1` esos rechazos conservan además la cabecera `WWW-Authenticate: Bearer`
(RFC 6750).

| Estado | `codigo` | Caso |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Bean Validation; `errors` contiene campo → mensaje |
| 400 | `INVALID_REQUEST` | Regla de negocio o argumento inválido genérico |
| 400 | `EMAIL_ALREADY_EXISTS` | Registro con correo existente |
| 400 | `CAPTCHA_FAILED` | Turnstile ausente o rechazado |
| 400 | `PASSWORD_CURRENT_INCORRECT`, `PASSWORD_SAME_AS_CURRENT`, `PASSWORD_TOO_SHORT` | Cambio de contraseña |
| 400 | `TASK_DAILY_LIMIT_REACHED` | Tope de tareas nuevas por día (30; día en la zona del perfil) |
| 400 | `LABEL_LIMIT_REACHED` | Tope de etiquetas por cuenta (30) |
| 400 | `ATTACHMENT_LIMIT_REACHED` | Tope de archivos por tarea (10) |
| 400 | `STORAGE_LIMIT_REACHED` | Espacio total de archivos por cuenta (200 MB) |
| 400 | `SUBTASK_LIMIT_REACHED`, `REMINDER_LIMIT_REACHED` | Topes por tarea (100 subtareas, 20 recordatorios) |
| 401 | `SESSION_INVALID` | Sesión ausente, token o refresh inválidos o expirados |
| 401 | `AUTH_INVALID_CREDENTIALS` | Credenciales de inicio de sesión incorrectas |
| 401 | `ACCOUNT_DELETE_WRONG_PASSWORD` | Contraseña incorrecta al eliminar la cuenta |
| 401 | `OAUTH_STATE_INVALID` | `state` OAuth inválido, usado o expirado |
| 401 | `RESOURCE_ACCESS_DENIED` | Etiqueta o adjunto de otra cuenta (comportamiento heredado de v1) |
| 403 | `CSRF_INVALID` | Escritura v2 sin token CSRF o con token incorrecto |
| 403 | `ACCESS_DENIED` | Rol insuficiente o autorización denegada |
| 404 | `RESOURCE_NOT_FOUND` | Recurso inexistente o ajeno |
| 404 | `LABEL_NOT_FOUND` | Etiquetas inexistentes o ajenas al asociarlas a una tarea |
| 409 | `RESOURCE_CONFLICT` | Recurso duplicado genérico o restricción única de la base |
| 409 | `LABEL_DUPLICATE` | Nombre de etiqueta repetido |
| 409 | `OAUTH_EMAIL_ACCOUNT_EXISTS`, `OAUTH_IDENTITY_CONFLICT` | Conflictos de identidad OAuth |
| 409 | `CONCURRENT_MODIFICATION` | Versión obsoleta o edición concurrente |
| 413 | `FILE_TOO_LARGE` | Archivo o solicitud multipart demasiado grande |
| 413 | `PAYLOAD_TOO_LARGE` | Cuerpo sin archivos de más de 256 KB |
| 429 | `RATE_LIMITED` | Límite de solicitudes (cabecera `Retry-After`) |
| 500 | `INTERNAL_ERROR` | Error interno sin detalles sensibles |

Otros estados usados: 200 y 201 en éxito; 405 y 415 (`INVALID_REQUEST`) para método o tipo de contenido no admitidos.

Límites y trazabilidad:

- Los endpoints sensibles de autenticación (`login`, `registro`, `recuperación`, `restablecimiento`, OAuth, cambio de contraseña y eliminación de cuenta) limitan por IP remota y ruta (`app.rate-limit.auth-requests` por `app.rate-limit.auth-window-seconds`). El limitador en memoria es por instancia para la demo local.
- `refresh` limita también por IP y ruta, con cupo propio (`app.rate-limit.refresh-requests`, 300 por defecto): una red compartida no debe agotar la renovación de los demás.
- Las escrituras autenticadas (`POST`, `PUT`, `PATCH`, `DELETE`) se limitan por cuenta en la misma ventana (`app.rate-limit.write-requests`, 120 por defecto).
- Las lecturas autenticadas se limitan igual (`app.rate-limit.read-requests`, 600 por defecto).
- El inicio de sesión se limita además por cuenta, sin importar la IP: 30 intentos cada 15 minutos (`app.rate-limit.login-per-account`). Los navegadores donde la cuenta ya inició sesión usan un cupo aparte, así que agotarlo desde fuera no bloquea al titular en ellos ([ADR-0013](../adr/0013-navegadores-conocidos.md)).
- La recuperación envía como máximo 3 correos por cuenta cada 15 minutos (`app.rate-limit.recovery-per-account`). La respuesta es idéntica al superarlo.
- Los topes de cantidad (`app.limits.*`) solo impiden crear: lo existente por encima del tope se conserva. Cada cuenta serializa sus creaciones para que dos peticiones simultáneas no lo superen. Rigen también en `/api/v1`.
- Las llamadas HTTP salientes (Turnstile/OAuth) usan timeouts de conexión y lectura configurables (`HTTP_CONNECT_TIMEOUT_SECONDS`, `HTTP_READ_TIMEOUT_SECONDS`).
- Todas las respuestas incluyen `X-Request-Id`; un valor entrante válido se propaga y el resto se reemplaza por un UUID. El identificador se registra en logs y nunca incluye datos personales.

## Migración desde v1

La guía para consumidores está en [v1-migration.md](./v1-migration.md).

1. Desplegar API v2 junto con v1.
2. Migrar el cliente web a cookies y CSRF.
3. v1 está deprecada desde 2026-12-21 y responde `Deprecation`, `Sunset` y
   `Link rel="deprecation"` en `/api/v1/**`. Retirada prevista: 2027-04-20
   ([ADR-0010](../adr/0010-calendario-retirada-api-v1.md)).
4. Retirar v1 únicamente mediante una release incompatible autorizada (3.0.0).

Referencias: `src/main/java/.../controller/AuthV2Controller.java`,
`src/main/java/.../config/SecurityConfig.java`, `docs/incidents/2026-12-14-oauth-release.md`.
