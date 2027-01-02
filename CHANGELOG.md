# Changelog

All notable changes to this project will be documented in this file. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Security
- Imágenes de MySQL 8.4.13 (reconstruida) y Mailpit 1.35.1 con los parches publicados del sistema y de sus binarios.
- Los JWT se firman y verifican con Nimbus (la librería que ya usa Spring Security) y se retira `jjwt-impl`, con un aviso (CVE-2026-142242) sin versión corregida. El formato HS256, los claims y la clave no cambian: las sesiones abiertas siguen siendo válidas.
- Un enlace de recuperación solo puede consumirse una vez, incluso con dos solicitudes simultáneas. La vinculación OAuth comprueba la sesión también al volver del proveedor.
- El límite de peticiones compara la ruta decodificada: `/auth/%6Cogin` lo evitaba. Se añade un límite de inicio de sesión y de correos de recuperación por cuenta, uno de lecturas, y se incluyen cambio de contraseña y eliminación de cuenta.
- Agotar a propósito el cupo de login de una cuenta ya no bloquea a su titular en los navegadores donde entró antes, ni tras restablecer la contraseña (ADR-0013).
- El login exige el correo exacto: MySQL ignora acentos y cada variante tenía su propio cupo.
- Los cuerpos sin archivos de más de 256 KB se rechazan con `413` antes de deserializarlos.
- El inicio de sesión con un correo inexistente tarda lo mismo que con uno registrado, y la recuperación no espera al servidor de correo.
- El OAuth heredado de v1 rechaza correos que el proveedor declara sin verificar.
- La cabecera `Forwarded` del cliente ya no evita el límite por IP (`server.forward-headers-strategy=native`).
- Restablecer la contraseña por correo desvincula los proveedores OAuth, y vincular uno exige que la sesión siga abierta.
- Cambiar la contraseña durante un inicio de sesión en curso impide que la anterior abra la sesión.
- Cambiar de zona horaria no reinicia el tope diario de tareas: máximo el doble en 24 horas.
- Las búsquedas, filtros y etiquetas limitan el tamaño de página; calendario, próximas y recordatorios tienen un máximo de filas.
- Swagger y `/v3/api-docs` quedan desactivados en el perfil `prod`.

### Added
- Copia diaria cifrada de MySQL y adjuntos a Azure Blob Storage, con caducidad automática y aviso por correo si falla (`scripts/backup`).
- `DELETE /api/v2/auth/identidades/{provider}` desvincula un proveedor OAuth.
- Topes de espacio por cuenta (200 MB), subtareas (100) y recordatorios (20) por tarea, con códigos propios.
- `GET /api/v2/auth/identidades` lista los proveedores OAuth vinculados a la cuenta. Completar un callback revoca la sesión previa del navegador en lugar de acumularla.
- La demo integrada usa `GOOGLE_CLIENT_ID` y `GITHUB_CLIENT_ID` como client ID del frontend cuando los `NEXT_PUBLIC_*` están vacíos.
- Limpieza diaria de refresh, enlaces de recuperación y estados OAuth a las 03:30 UTC. Política de retención y plan de activación en ADR-0012.
- Topes configurables: 30 tareas nuevas por día, 30 etiquetas por cuenta y 10 archivos por tarea, con códigos de error propios. Límite de 120 escrituras por minuto y cuenta.

### Changed
- La imagen de la API parte de `eclipse-temurin:21-jre-alpine` en lugar de la variante Ubuntu. Conserva el usuario `spring` (UID 100, GID 101): el volumen de adjuntos no necesita cambios.
- Los recordatorios vencidos se procesan cada 10 segundos (antes 60) para que el aviso llegue a su hora; `REMINDERS_POLL_INTERVAL_MS` lo ajusta.
- Sesiones web: acceso de hasta 15 minutos, 14 días sin renovación, máximo 30 días y diez sesiones por cuenta. V11 conserva el inicio al rotar y se serializan las renovaciones concurrentes (ADR-0011).

- V12: el calendario y los próximos vencimientos usan un índice por usuario y fecha; se retiran cinco índices redundantes o sin uso y la base valida el estado de los recordatorios.
- La conexión a la base se libera al terminar cada servicio (`spring.jpa.open-in-view=false`) y no se retiene durante las llamadas a OAuth ni al SMTP, que ahora tiene timeouts.

### Fixed
- Cerrar una sesión desde otro dispositivo, o superar las diez, ya no cierra todas cuando el dispositivo cerrado intenta renovar.
- Renombrar un paso sin enviar `completada` ya no lo desmarca.
- Las contraseñas de más de 72 bytes y las fechas fuera de 1000–9999 responden `400` con su motivo en lugar de `500`.
- Eliminar una cuenta grande usa un número fijo de consultas y espera a las subidas en curso; el login no retiene conexiones durante BCrypt.
- El listado ordenado por vencimiento deja al final las tareas sin fecha. MySQL las ponía primero y, con más de una página, ocultaban las entregas urgentes. El orden desempata por `id` para que la paginación no repita ni omita tareas.
- Renovar la sesión tiene un cupo propio de 300 por minuto e IP. Con el de 20, varias personas en la misma red podían perder la sesión.
- Eliminar una tarea borra también sus archivos del disco (ADR-0003). El borrado ocurre tras confirmar la transacción.
- JSON inválido, parámetros mal formados, rutas inexistentes y métodos no admitidos responden `4xx` en lugar de `500`.
- El documento OpenAPI describe el payload real de cada respuesta v2 (antes 26 operaciones exponían un `ApiResponse` sin tipo) y documenta los errores con el sobre `ApiResponse` que emite la API, no con `ErrorResponse`. Los DTO de respuesta declaran sus campos obligatorios y anulables. Se elimina la clase `ErrorResponse`, que no se usaba.
- Crear recordatorios o subtareas a la vez ya no permite superar el tope por tarea.
- Un archivo subido se borra del disco si la transacción no llega a confirmarse.
- Los recordatorios vencidos se procesan en lotes de 200 y sin una consulta por tarea.

### Deprecated
- `/api/v1/**` queda deprecada desde 2026-12-21; retirada prevista el 2027-04-20 (ADR-0010). Sus respuestas incluyen `Deprecation`, `Sunset` y `Link rel="deprecation"`.

## [2.0.0] - 2026-12-21

Primera versión pública con la API v2. Versión mayor por el cambio de plataforma (Spring Boot 4, Jackson 3) y del modelo de sesión web; `/api/v1` sigue disponible durante la ventana de migración. Compatible con `gtm-frontend` 1.0.0.

### Added
- API v2 con sesión en cookies `HttpOnly`, CSRF y refresh rotativo; OAuth con `state` y PKCE.
- Sesiones activas, recuperación de contraseña, eliminación de cuenta y recordatorios internos.
- Filtros combinados, rango de calendario, control optimista con `409` y salud sanitizada para administradores.
- Límites de peticiones, timeouts HTTP e identificador de correlación.
- Demo local integrada, CodeQL, escaneo Trivy, SBOM y verificación de secretos en el JAR.
- Campo `codigo` estable en las respuestas de error (ADR-0009); el texto de `message` deja de ser contractual.
- Los rechazos de la cadena de seguridad (sesión, CSRF, rol) responden con el mismo sobre y `SESSION_INVALID`, `CSRF_INVALID` o `ACCESS_DENIED`; v1 conserva `WWW-Authenticate: Bearer`.
- `version` opcional en `PUT/PATCH /tareas/{id}`: una versión obsoleta responde `409 CONCURRENT_MODIFICATION` sin aplicar cambios.
- README principal en inglés con versión en español, `ROADMAP.md` y `THIRD_PARTY_NOTICES.md`.

### Changed
- Spring Boot 4.2, Jackson 3, Flyway 12 y Maven 3.10.
- Las fechas siguen una política UTC global.
- `/api/v1` se mantiene con Bearer durante la ventana de migración; los clientes nuevos deben usar `/api/v2`.
- Titular del copyright de la licencia MIT: JaredChR.
- La imagen `maven` del builder se actualiza a mano para mantener Java 21.

### Fixed
- Construcción Docker, contrato de etiquetas en tareas, cookie CSRF entre lecturas y consultas N+1.
- Las denegaciones de Spring Security lanzadas dentro de la aplicación responden `403`/`401` en lugar de `500`; un `NullPointerException` responde `500` y no `400`.
- La respuesta de una edición de tarea devuelve la versión ya incrementada.
- Con Docker Compose y un `.env` copiado de `.env.example`, el correo usa el servicio `mailpit` y la demo arranca sin cambios; el lanzador ajusta la URL de la API a `APP_PORT`.

### Security
- Adjuntos privados con validación de contenido, autorización por objeto al crear y logs sanitizados.
- Clave JWT unificada con HS256 obligatorio y Turnstile cerrado ante falta de configuración.
- Retirado el JAR de `v1.1.0` (`GTM-SEC-001`).

## [1.1.1] - 2025-12-01
### Added
- Protección anti-bots en autenticación usando Cloudflare Turnstile: validación del token recibido del frontend para el flujo de registro/login.

### Changed
- Bump de versión del artefacto a `1.1.1` y actualización del README con la nueva versión.

## [1.1.0] - 2025-11-28
### Added
- Login social vía OAuth2 con Google y GitHub: intercambio de `code`/`access_token`, obtención de perfil (incluyendo email primario en GitHub) y emisión de JWT + refresh propios.
- Endpoint público `POST /api/v1/auth/oauth/login` para completar el flujo social desde el frontend.
- Propiedades de configuración para proveedores (`oauth.google.*`, `oauth.github.*`) en el archivo de ejemplo.

### Changed
- Bump de versión del artefacto a `1.1.0` y actualización del README con la nueva versión.

## [1.0.0] - 2025-11-27
### Added
- API pública para autenticación (registro, login, refresh, logout, validación) con JWT HS256 y refresh tokens persistidos.
- CRUD completo de tareas, subtareas, etiquetas, adjuntos y perfil de usuario con validaciones, paginación y filtrado.
- Migraciones Flyway para crear esquema inicial y sembrar datos base, más datos locales de desarrollo.
- Documentación OpenAPI/Swagger (`/swagger`, `/v3/api-docs`) y JavaDocs generables con Maven.
- Dockerfile multi-stage y `docker-compose.yml` con servicio MySQL y healthchecks listos para desarrollo.
- Suite de pruebas unitarias e integradas con cobertura JaCoCo (70% líneas / 60% ramas mínimas).
- Observabilidad inicial con Spring Boot Actuator (`/actuator/health` público, resto protegido).

### Changed
- Versionado del artefacto a `1.0.0` con metadata de licencia, desarrollador y SCM completa.
- Documentación alineada al puerto por defecto `2828` y ejemplos de configuración actualizados.
- Pipeline CI/CD inicial preparado para linting del Dockerfile, pruebas Maven e imagen de contenedor.

### Security & Privacy
- Reglas de autorización claras por rol (USER/ADMIN) y CORS configurable por entorno.
- Exclusión explícita de `.env` y secretos del contexto de build y de las imágenes publicadas.

[Unreleased]: https://github.com/JaredChR/gtm-api/compare/v2.0.0...HEAD
[2.0.0]: https://github.com/JaredChR/gtm-api/compare/v1.1.1...v2.0.0
