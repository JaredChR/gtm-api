[English](README.md) · **Español**

# GTM API — Gestor de Tareas Moderno

Backend REST de GTM, una agenda académica para estudiantes, construido con
**Java 21**, **Spring Boot 4.2.0**, **MySQL 8.4**, **Flyway** y
**Spring Security**. Expone la API web v2 basada en cookies `HttpOnly` + CSRF y
mantiene la API v1 con `Bearer` durante la ventana de migración.

La interfaz web vive en el repositorio complementario
[JaredChR/gtm-frontend](https://github.com/JaredChR/gtm-frontend) (Next.js).

## Estado del proyecto

- **Primera versión pública: [v2.0.0](https://github.com/JaredChR/gtm-api/releases/tag/v2.0.0)**
  (2026-12-21), junto con gtm-frontend v1.0.0. Evidencia en
  [`docs/operations/release-validation.md`](docs/operations/release-validation.md)
  (`GTM-QA-008`).
- **Accesibilidad:** las comprobaciones automáticas (axe, teclado, reflow, zoom
  al 200 %) se ejecutan en el CI del frontend, y un recorrido manual con NVDA,
  zoom al 200 % y móvil real no encontró incidencias (`GTM-QA-006`). No es una
  certificación de conformidad WCAG.
- **La API v1 está deprecada** y su retirada está prevista para el 2027-04-20 (ADR-0010).
- **Sin despliegue público.** No hay proveedor contratado; existe solo una
  configuración productiva de referencia (ver
  [Configuración productiva de referencia](#configuración-productiva-de-referencia-gtm-infra-008)).

## Capturas de pantalla

Este repositorio no contiene capturas. Las evidencias visuales de la aplicación
están en el frontend:
[gtm-frontend/docs/presentation](https://github.com/JaredChR/gtm-frontend/tree/main/docs/presentation).

## Funcionalidades actuales

- **Sesión web v2**: login/registro/logout, cookies `gtm_session` y `gtm_refresh`
  (`HttpOnly`, `SameSite` configurable, `Secure` bajo HTTPS), CSRF con
  `XSRF-TOKEN`/`X-XSRF-TOKEN`, refresh opaco hasheado SHA-256 con rotación y
  revocación total ante reutilización.
- **OAuth opcional (Google/GitHub)**: flujo gestionado por el servidor con
  `state` de un solo uso, PKCE S256, binding de navegador y vinculación a una
  cuenta existente solo desde sesión autenticada (ADR-0006).
- **Cuenta y perfil**: perfil (`GET/PUT /api/v2/usuarios/perfil`), cambio de
  contraseña con revocación de sesiones, listado/revocación de sesiones propias,
  recuperación de contraseña con token de un solo uso (30 min por defecto) y
  eliminación de cuenta con limpieza de datos, adjuntos y sesiones.
- **Tareas**: CRUD con PATCH parcial, `etiquetasIds`, filtros combinados
  (estado, prioridad, etiqueta, texto, rango temporal), paginación/orden
  validados, rango de calendario, próximos vencimientos, estadísticas y bloqueo
  optimista (`version` opcional; conflicto `409` con
  `codigo: CONCURRENT_MODIFICATION`).
- **Subtareas y etiquetas** por usuario con aislamiento de propiedad.
- **Adjuntos privados** por tarea: almacenamiento fuera de estáticos, límite
  8 MB (8 000 000 bytes), validación de MIME/extensión/firma binaria, descarga
  autorizada y compensación ante errores.
- **Recordatorios internos** por tarea: programación en UTC, procesador periódico
  con aviso único (`PENDIENTE → NOTIFICADO`), cancelación en tareas cerradas y
  marcado como leído. No se envían correos.
- **Administración**: `GET /api/v2/admin/health` sanitizado solo para rol `ADMIN`.
- **Endurecimiento**: Turnstile falla cerrado si está habilitado sin secreto,
  límites de abuso en autenticación, timeouts HTTP salientes, cabecera
  `X-Request-Id` con correlación en logs y sanitización de PII/secretos.
- Respuestas homogéneas (`ApiResponse`/`PageResponse`), errores centralizados
  con `codigo` estable (ADR-0009) y documentación OpenAPI (Springdoc).

## Arquitectura

Aplicación Spring Boot en capas `controller → services → repository → domain`,
con DTO y mappers en el límite HTTP. Flyway gestiona el esquema MySQL e
Hibernate lo valida. En desarrollo el frontend (`http://localhost:3000`) consume
`http://localhost:2828/api/v2` con CORS restringido; en producción se recomienda
un proxy inverso TLS de mismo origen.

- Componentes, modelo de datos y secuencias:
  [`docs/architecture/overview.md`](docs/architecture/overview.md) (`GTM-OSS-004`).
- Decisiones de arquitectura: [índice de ADR](docs/adr/README.md).

Las clases y conceptos de dominio se nombran en español (por ejemplo `Tarea`,
`Etiqueta`, `Recordatorio`), al igual que las rutas de los recursos de la API.

```text
src/main/java/io/github/jaredmcc4/gtm/
├── config/       # Seguridad, CORS, OpenAPI, HTTP, carga de archivos
├── controller/   # Controladores REST, filtros, correlación y manejo HTTP
├── domain/       # Entidades JPA y enums
├── dto/          # DTO de entrada/salida y filtros
├── exception/    # Excepciones y GlobalExceptionHandler
├── mapper/       # Transformaciones entidad ↔ DTO
├── repository/   # Repositorios JPA y consultas Criteria
├── services/     # Reglas de negocio y sesiones
└── util/, validator/
src/main/resources/
├── application.properties
└── db/migration/ # V1..V11 (no editar migraciones aplicadas)
docs/
├── api/          # Contrato v2 y guía de migración desde v1
├── adr/          # Decisiones de arquitectura
├── architecture/ # Visión general y diagramas
├── incidents/    # Incidentes documentados
├── operations/   # Release, backup, rendimiento, producción, cadena de suministro
└── security/     # Matriz de regresión de seguridad
scripts/          # Lanzador de la demo y verificaciones auxiliares
```

## Stack

Versiones según [`pom.xml`](pom.xml) y los archivos Compose:

- Java 21, Spring Boot 4.2.0 (Web MVC, Validation, Security 7, OAuth2 Resource
  Server/Client, Actuator, Mail), Jackson 3 y Springdoc OpenAPI 3.3.1.
- Spring Data JPA + Hibernate 7.4, MySQL 8.4, Flyway 12.11.0.
- Nimbus JOSE JWT 10.11.1 para los JWT (`jjwt-api` 0.13.0 solo decodifica `JWT_KEY`).
- JUnit 5, Mockito, Spring Boot Test, Spring Security Test, AssertJ, H2 (perfil
  de pruebas) y JaCoCo 0.8.16 (umbrales 70 % líneas / 60 % ramas).
- Docker multi-stage y Docker Compose (MySQL 8.4 + Mailpit opcional).

## Requisitos

- JDK 21.
- Docker y Docker Compose (MySQL 8.4 y Mailpit).
- Git. El proyecto incluye Maven Wrapper (`mvnw` / `mvnw.cmd`); no es necesario
  instalar Maven.
- Node.js solo para el lanzador de la demo integrada (`scripts/demo-up.mjs`).

## Instalación

```powershell
git clone https://github.com/JaredChR/gtm-api.git
cd gtm-api
Copy-Item .env.example .env
# Edita .env con valores locales; no lo confirmes en Git
```

Para la demo integrada, clona también
[gtm-frontend](https://github.com/JaredChR/gtm-frontend) como directorio
hermano (por ejemplo `H:/GTM/gtm-api` y `H:/GTM/gtm-frontend`).

## Configuración

No hay secretos versionados. Copia `.env.example` a `.env` (ignorado por Git) y
define valores locales:

| Variable | Uso |
|---|---|
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_ROOT_PASSWORD` | Base local y credenciales de Compose |
| `JWT_KEY` | Secreto HMAC-SHA256 (≥ 32 bytes, idealmente Base64 aleatorio) |
| `CORS_ALLOWED_ORIGINS` | Origen del frontend (por defecto `http://localhost:3000`) |
| `UPLOAD_DIR` | Directorio privado de adjuntos |
| `SERVER_PORT`, `APP_TIME_ZONE` | Puerto de la API (2828) y zona horaria de la aplicación (`UTC`) |
| `COOKIE_SECURE`, `COOKIE_SAME_SITE`, `REFRESH_TOKEN_DAYS` | Política de cookies/sesión |
| `APP_RETENTION_CRON` | Limpieza diaria de credenciales a las 03:30 UTC; `-` la desactiva. Revisar [ADR-0012](docs/adr/0012-retencion.md) antes de actualizar. El operador debe limitar los respaldos a 30 días. |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`, `APP_WEB_URL`, `PASSWORD_RESET_EXPIRATION_MINUTES` | Recuperación con Mailpit/SMTP. `MAIL_HOST`/`MAIL_PORT` aplican al ejecutar la API en el host; con Docker Compose la API usa el servicio `mailpit` salvo que se definan `COMPOSE_MAIL_HOST`/`COMPOSE_MAIL_PORT` |
| `RATE_LIMIT_*`, `HTTP_*_TIMEOUT_SECONDS` | Límites de autenticación y escritura y timeouts salientes |
| `LIMIT_TASKS_PER_DAY`, `LIMIT_LABELS_PER_USER`, `LIMIT_ATTACHMENTS_PER_TASK` | Topes de creación: 30, 30 y 10 por defecto |
| `TURNSTILE_ENABLED`, `TURNSTILE_SECRET_KEY` | CAPTCHA; en local puede usarse la clave oficial de prueba |
| `GOOGLE_*`, `GITHUB_*`, `OAUTH_STATE_EXPIRATION_MINUTES` | OAuth opcional en desarrollo |
| `FRONTEND_PORT`, `NEXT_PUBLIC_*` | Solo demo integrada (`docker-compose.demo.yml`); valores públicos de build; los client ID de OAuth vacíos usan `GOOGLE_CLIENT_ID`/`GITHUB_CLIENT_ID` |

Las variables se resuelven desde el entorno o `.env`; en Docker Compose solo se
pasan las variables explícitas del `environment` del servicio `api`.
Los puertos publicados en el host pueden ajustarse con `APP_PORT` (2828),
`MYSQL_PORT` (3307) y `MAILPIT_UI_PORT` (8025).

## Ejecución

### Docker Compose

```powershell
Copy-Item .env.example .env
# Edita .env con valores locales; no lo confirmes en Git
docker compose config -q
docker compose up --build -d --wait
docker compose ps
Invoke-RestMethod http://localhost:2828/actuator/health
```

- API: `http://localhost:2828` (los puertos se publican solo en `127.0.0.1`).
- Mailpit UI (correo local): `http://localhost:8025`.
- Los volúmenes `db_data` y `uploads` preservan datos entre reinicios. No los
  elimines sin autorización y respaldo.

### Demo local integrada (frontend + API + MySQL + Mailpit)

Con ambos repositorios clonados como hermanos (`H:/GTM/gtm-api` y
`H:/GTM/gtm-frontend`), el backend incluye un compose adicional que construye el
frontend sin acoplar los repositorios:

```powershell
# Desde gtm-api, con .env local configurado
node scripts/demo-up.mjs
# Usa la URL de frontend impresa por el lanzador (p. ej. 3001 si 3000 está ocupado)
Invoke-RestMethod http://localhost:3001/api/health
Invoke-RestMethod http://localhost:2828/actuator/health
```

- El lanzador comprueba el puerto preferido `FRONTEND_PORT` (3000 por defecto)
  y, si está ocupado, usa el siguiente libre (3001, 3002, etc.) sin detener
  otros servicios. También ajusta de forma coherente `NEXT_PUBLIC_APP_URL`,
  `CORS_ALLOWED_ORIGINS`, `APP_WEB_URL` y los redirect URIs de OAuth, e imprime
  la URL final de la aplicación.
- Aplicación web: `http://localhost:3000` (o el puerto alternativo indicado).
- API: `http://localhost:2828`; Mailpit: `http://localhost:8025`.
- Las variables `NEXT_PUBLIC_*` del compose son argumentos de build públicos; no
  colocar secretos en ellas.
- Si se usa el puerto alternativo y OAuth está habilitado, hay que autorizar en
  el proveedor los redirect URIs con ese puerto.
- También puede ejecutarse Compose directamente
  (`docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d --wait`);
  en ese caso, para un puerto de frontend distinto, ajustar `FRONTEND_PORT`,
  `NEXT_PUBLIC_APP_URL`, `APP_WEB_URL`, `CORS_ALLOWED_ORIGINS` y los redirect
  URIs de OAuth de forma coherente.
- `docker-compose.demo.yml` usa el contexto `../gtm-frontend`; cada repositorio
  conserva su ejecución independiente y su propio Dockerfile.

### Ejecución local sin contenedor de API

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11' # ajusta a tu JDK 21
.\mvnw.cmd spring-boot:run
```

Flyway aplica el esquema y las migraciones al arrancar. El perfil de pruebas
versionado usa H2 en memoria; no contiene credenciales reales.

### Configuración productiva de referencia (`GTM-INFRA-008`)

No hay proveedor contratado ni despliegue público realizado. La configuración
de referencia para un futuro despliegue autorizado está en
[`docs/operations/production-runbook.md`](docs/operations/production-runbook.md),
con [`docker-compose.prod.yml`](docker-compose.prod.yml) (imágenes por digest,
red interna sin MySQL público, límites de recursos y rotación de logs) y la
plantilla sanitizada
[`docs/operations/production.env.example`](docs/operations/production.env.example).
Incluye perfil `prod`, cookies `Secure`, proxy TLS de mismo origen, backups,
logs, verificación y rollback. El despliegue real corresponde a
`GTM-INFRA-009` y requiere autorización.

## Pruebas y cobertura

```powershell
.\mvnw.cmd clean verify -P integration-tests
```

- Cifras de referencia (2026-12-21, según
  [`release-validation.md`](docs/operations/release-validation.md)):
  **388 pruebas unitarias y 29 de integración**, JaCoCo OK.
- Incluye pruebas unitarias, de controlador, repositorio, seguridad e
  integración (sesión v2, OAuth, recuperación/eliminación, sesiones,
  recordatorios, concurrencia, códigos de error estables, contrato OpenAPI,
  salud admin, rate limiting).
- `FlywayMigrationTest` valida V1-V11 contra MySQL real cuando se define
  `TEST_DB_URL` con motor MySQL y credenciales de prueba; el CI provisiona MySQL
  8.4.
- `ListQueriesIntegrationTest` verifica que el listado paginado con etiquetas
  usa un número acotado de sentencias SQL (`@BatchSize(100)` en `Tarea.etiquetas`).
- Línea base de rendimiento API/SQL/Web Vitals: [`docs/operations/performance-baseline.md`](docs/operations/performance-baseline.md).
- Backup y restauración verificada: [`docs/operations/backup-restore.md`](docs/operations/backup-restore.md)
  (`scripts/verify-backup-restore.ps1`).
- Reportes JaCoCo en `target/site/jacoco/index.html` y XML consolidado; el build
  falla si no se cumplen los umbrales.

## Contrato de API y documentación

- Contrato v2: [`docs/api/v2-contract.md`](docs/api/v2-contract.md)
- Migración desde v1: [`docs/api/v1-migration.md`](docs/api/v1-migration.md)
- Swagger UI: `http://localhost:2828/swagger`
- OpenAPI JSON: `http://localhost:2828/v3/api-docs`
- Los errores de la aplicación incluyen un campo estable `codigo` (por ejemplo
  `VALIDATION_ERROR`, `CONCURRENT_MODIFICATION`, `RATE_LIMITED`) que los
  clientes deben usar para decidir y traducir; `message` es solo informativo
  ([ADR-0009](docs/adr/0009-codigos-de-error-estables.md)).
- Fechas: la API v2 serializa instantes ISO-8601 UTC con `Z` y acepta `Z` u
  offsets; la conexión MySQL fuerza sesión UTC (ADR-0007).

La API v1 (`/api/v1`) está **deprecada desde 2026-12-21 y su retirada está
prevista para el 2027-04-20** (ADR-0010). Sigue disponible para clientes Bearer
hasta entonces; cada respuesta v1 incluye `Deprecation`, `Sunset` y un `Link` a
la [guía de migración](docs/api/v1-migration.md). El frontend ya usa `/api/v2`
con cookies y CSRF.

Documentación operativa:

- Validación de release (`GTM-QA-008`): [`docs/operations/release-validation.md`](docs/operations/release-validation.md)
- Configuración productiva de referencia (`GTM-INFRA-008`): [`docs/operations/production-runbook.md`](docs/operations/production-runbook.md)
- Cadena de suministro, acciones e imágenes fijadas (`GTM-DEP-007`): [`docs/operations/supply-chain.md`](docs/operations/supply-chain.md)
- Revisión de herramientas/plugins (`GTM-DEP-006`): [`docs/operations/tooling.md`](docs/operations/tooling.md)
- Historial de cambios: [`CHANGELOG.md`](CHANGELOG.md)
- Caso de estudio: [`docs/case-study.md`](docs/case-study.md)

## Migraciones

- `V1__create_initial_schema.sql`: esquema inicial.
- `V2__seed_initial_data.sql`: roles y cuenta admin histórica.
- `V3__harden_seed_and_indexes.sql`: deshabilita la cuenta admin sembrada y
  consolida índices compuestos.
- `V4__password_reset_tokens.sql`: tokens de recuperación hasheados.
- `V5__recordatorios.sql`: recordatorios internos.
- `V6__task_version.sql`: columna `version` para bloqueo optimista.
- `V7__oauth_identities_and_states.sql`: identidades OAuth y estados PKCE.
- `V8__oauth_state_hash_varchar.sql`: alinea hashes OAuth con el mapeo JPA.
- `V9__password_reset_token_hash_varchar.sql`: alinea `token_hash` de recuperación con el mapeo JPA.
- `V10__temporal_policy_utc.sql`: documenta en el esquema la política temporal UTC global (ADR-0007).
- `V11__session_lifetime.sql`: conserva el inicio de sesión al renovar. Acceso de hasta 15 minutos, 14 días de inactividad, 30 días en total y diez sesiones web por cuenta ([ADR-0011](docs/adr/0011-sesiones-web.md)).

No se editan migraciones aplicadas; cualquier cambio de esquema se añade como
migración incremental y se prueba sobre base vacía y actualizada.

## Seguridad

- Política de seguridad y reporte de vulnerabilidades: [`SECURITY.md`](SECURITY.md).
  No abras issues públicos con datos sensibles.
- La API v2 usa cookies `HttpOnly` gestionadas por el servidor y protección
  CSRF en escrituras; los tokens no se guardan en `localStorage` ni
  `sessionStorage` ([ADR-0001](docs/adr/0001-sesion-web-v2-cookies-csrf.md)).
- Matriz de regresión de seguridad (`GTM-QA-007`): [`docs/security/regression-matrix.md`](docs/security/regression-matrix.md)
- Incidente histórico de secretos OAuth: [`docs/incidents/2026-12-14-oauth-release.md`](docs/incidents/2026-12-14-oauth-release.md)

## Contribución y gobernanza

- Guía de contribución: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- Código de conducta: [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md)
- Política de seguridad: [`SECURITY.md`](SECURITY.md)
- Guía para agentes de desarrollo: [`AGENTS.md`](AGENTS.md)

### Mantener las traducciones sincronizadas

`README.md` (inglés, principal) y `README.es.md` (español) deben describir lo
mismo. Cualquier cambio en uno de ellos debe reflejarse en el otro dentro del
mismo PR.

## Hoja de ruta

Consulta [`ROADMAP.md`](ROADMAP.md).

## Proyecto relacionado

- Frontend (Next.js): [JaredChR/gtm-frontend](https://github.com/JaredChR/gtm-frontend)

## Licencia y autor

MIT - consulta [LICENSE](LICENSE). El inventario de licencias de terceros está
en [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

Mantenedor: Jared Ch ([@JaredChR](https://github.com/JaredChR)).
