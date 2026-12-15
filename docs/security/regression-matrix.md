# Matriz de regresión de seguridad (`GTM-QA-007`)

- Fecha: 2026-12-15
- Alcance: aislamiento entre cuentas, sesión/CSRF, OAuth, archivos privados,
  configuración, límites y datos.
- Las pruebas automatizadas son controles de regresión; no sustituyen una
  prueba de penetración ni la revisión manual de despliegue.

## Matriz de riesgos y evidencia

| Riesgo | Control implementado | Pruebas de regresión |
|---|---|---|
| Acceso entre cuentas a tareas/etiquetas/subtareas/recordatorios/adjuntos | Resolución de usuario desde cookie/JWT, consultas filtradas por `usuarioId` y validación de propiedad | `SecurityRegressionIntegrationTest`, `RecordatorioIntegrationTest`, `ObjectAuthorizationRegressionTest`, `AdjuntoServiceImplTest` |
| Escrituras v2 sin CSRF o con token incorrecto | `CookieCsrfTokenRepository` + `X-XSRF-TOKEN`; `NullAuthenticatedSessionStrategy` conserva la cookie entre lecturas | `AuthV2SessionIntegrationTest`, `SecurityRegressionIntegrationTest` |
| Robo/reutilización de refresh o sesión revocada | Hash SHA-256 de refresh, rotación y revocación total por reutilización | `AuthV2SessionIntegrationTest`, `ProfileSessionsIntegrationTest` |
| Logout/cambio de contraseña/eliminación de cuenta dejan sesión viva | Limpieza de cookies y revocación de refresh/sesiones | `AuthV2SessionIntegrationTest`, `ProfileSessionsIntegrationTest`, `RecoveryAccountIntegrationTest` |
| Fuga de tokens en JSON o almacenamiento web | Login/registro solo entregan DTO; cookies `HttpOnly`, `SameSite` y `Secure` configurables | `AuthV2SessionIntegrationTest`, E2E frontend `auth.spec.ts` y `security.spec.ts` |
| OAuth: state reutilizado, falta de PKCE, vinculación automática por correo | State hasheado de un solo uso, binding HttpOnly, PKCE S256, verificación de correo y vinculación autenticada | `OAuthV2SessionIntegrationTest` |
| Archivos fuera del directorio privado, MIME/extensión/firma falsos o traversal | Almacenamiento fuera de estáticos con nombre único, `FileValidator` y compensación ante error | `FileValidatorTest`, `AdjuntoServiceImplTest`, `SecurityRegressionIntegrationTest` |
| Fuerza bruta o abuso de autenticación | Rate limit por IP con `429` y `Retry-After`; tiempos de espera HTTP acotados | `RateLimitIntegrationTest`, `RateLimitFilter` |
| Enumeración/filtración en salud admin y errores | `/api/v2/admin/health` solo `ADMIN` con respuesta sanitizada; errores homogéneos; logs sin PII | `AdminHealthIntegrationTest`, `GlobalExceptionHandler`, `SecurityRegressionIntegrationTest` |
| Condiciones de carrera de edición | Bloqueo optimista con `version` y traducción a `409` | `OptimisticLockingIntegrationTest`, `AuthV2SessionIntegrationTest` |
| Deriva de esquema o índices | Flyway V1..V10 incremental, Hibernate `validate`, `FlywayMigrationTest` contra MySQL en CI | `FlywayMigrationTest`, `ListQueriesIntegrationTest` |
| Cabeceras/CORS/exposición web | CORS restringido a orígenes configurados, cabeceras de seguridad y CSP en frontend | `SecurityConfigTest`, E2E frontend `security.spec.ts` |

## Pruebas negativas añadidas

`SecurityRegressionIntegrationTest` verifica en API v2:

- Una segunda cuenta recibe `404`/`401` al leer o mutar tareas, etiquetas,
  subtareas, recordatorios y adjuntos de la primera cuenta, y no puede asociar
  etiquetas ajenas al crear tareas.
- La propietaria conserva la tarea y puede descargar su adjunto tras los
  intentos ajenos.
- La ruta de almacenamiento del adjunto queda bajo `app.upload.dir` y nunca bajo
  `static`; la respuesta no expone la ruta interna.
- Sesión ausente o cookie inválida -> `401`; CSRF ausente o incorrecto -> `403`;
  rol `USER` en `/api/v2/admin/health` -> `403`.
- Adjuntos con nombre `../` o MIME `application/pdf` con contenido que no es PDF
  -> `400` y sin filas persistidas.

## Riesgos residuales y acciones externas

- `GTM-SEC-001`: revocación/rotación de credenciales OAuth históricas y
  retirada del artefacto público por el propietario (ver
  `docs/incidents/2026-12-14-oauth-release.md`).
- Protección remota de `main` (checks obligatorios, revisión, push restringido)
  y escaneo automático de secretos/SCA en CI requieren configuración/autorización
  externa y están cubiertos por tareas de CI/DevOps posteriores.
- Respuestas `401` explícitas para etiquetas/adjuntos ajenos: niegan el acceso
  sin filtrar datos; revisar semántica `403/404` si se desea evitar confirmar
  existencia de IDs.
- No se ejecutó prueba de penetración externa ni revisión manual de la
  configuración del proveedor de producción.
