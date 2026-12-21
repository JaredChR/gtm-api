# GTM API — Gestor de Tareas Moderno

Backend REST de GTM (agenda académica) construido con **Java 21**, **Spring Boot 4.2.0**,
**MySQL 8.4**, **Flyway** y **Spring Security**. Expone la API web v2 basada en
cookies `HttpOnly` + CSRF y mantiene la API v1 con `Bearer` durante la ventana de
migración.

## Funcionalidades actuales

- **Sesión web v2**: login/registro/logout, cookies `gtm_session` y `gtm_refresh`
  (`HttpOnly`, `SameSite` configurable, `Secure` bajo HTTPS), CSRF con
  `XSRF-TOKEN`/`X-XSRF-TOKEN`, refresh opaco hasheado SHA-256 con rotación y
  revocación total ante reutilización.
- **Cuenta y perfil**: perfil (`GET/PUT /api/v2/usuarios/perfil`), cambio de
  contraseña con revocación de sesiones, listado/revocación de sesiones propias,
  recuperación de contraseña con token de un solo uso (30 min por defecto) y
  eliminación de cuenta con limpieza de datos, adjuntos y sesiones.
- **Tareas**: CRUD con PATCH parcial, `etiquetasIds`, filtros combinados
  (estado, prioridad, etiqueta, texto, rango temporal), paginación/orden
  validados, rango de calendario, próximos vencimientos y bloqueo optimista
  (`version`, conflicto `409`).
- **Subtareas y etiquetas** por usuario con aislamiento de propiedad.
- **Adjuntos privados** por tarea: almacenamiento fuera de estáticos, límite
  8 MB (8 000 000 bytes), validación de MIME/extensión/firma binaria, descarga autorizada y
  compensación ante errores.
- **Recordatorios internos** por tarea: programación en UTC, procesador periódico
  con aviso único (`PENDIENTE → NOTIFICADO`), cancelación en tareas cerradas y
  marcado como leído. No se envían correos.
- **Administración**: `GET /api/v2/admin/health` sanitizado solo para rol `ADMIN`.
- **Endurecimiento**: Turnstile falla cerrado si está habilitado sin secreto,
  límites de abuso en autenticación, timeouts HTTP salientes, cabecera
  `X-Request-Id` con correlación en logs y sanitización de PII/secretos.
- Respuestas homogéneas (`ApiResponse`/`PageResponse`), errores centralizados y
  documentación OpenAPI (Springdoc).

## Stack

- Java 21, Spring Boot 4.2.0 (Web MVC, Validation, Security 7, OAuth2 Resource
  Server, Actuator, Mail), Jackson 3 y Springdoc OpenAPI 3.2.
- Spring Data JPA + Hibernate 7.4, MySQL 8.4, Flyway 12.
- JJWT + Nimbus JOSE JWT.
- JUnit 5, Mockito, Spring Boot Test, AssertJ y JaCoCo (umbrales 70 % líneas /
  60 % ramas).
- Docker multi-stage y Docker Compose (MySQL 8.4 + Mailpit opcional).

## Estructura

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
└── db/migration/ # V1..V10 (no editar migraciones aplicadas)
docs/
├── api/v2-contract.md
├── adr/
└── incidents/
```

## Configuración

No hay secretos versionados. Copia `.env.example` a `.env` (ignorado por Git) y
define valores locales:

| Variable | Uso |
|---|---|
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_ROOT_PASSWORD` | Base local y credenciales de Compose |
| `JWT_KEY` | Secreto HMAC-SHA256 (≥ 32 bytes, idealmente Base64 aleatorio) |
| `CORS_ALLOWED_ORIGINS` | Origen del frontend (por defecto `http://localhost:3000`) |
| `UPLOAD_DIR` | Directorio privado de adjuntos |
| `COOKIE_SECURE`, `COOKIE_SAME_SITE`, `REFRESH_TOKEN_DAYS` | Política de cookies/sesión |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`, `APP_WEB_URL`, `PASSWORD_RESET_EXPIRATION_MINUTES` | Recuperación con Mailpit/SMTP |
| `RATE_LIMIT_*`, `HTTP_*_TIMEOUT_SECONDS` | Límites de autenticación y timeouts salientes |
| `TURNSTILE_ENABLED`, `TURNSTILE_SECRET_KEY` | CAPTCHA; en local puede usarse la clave oficial de prueba |
| `GOOGLE_*`, `GITHUB_*` | OAuth opcional en desarrollo |

Las variables se resuelven desde el entorno o `.env`; en Docker Compose solo se
pasan las variables explícitas del `environment` del servicio `api`.

## Ejecución con Docker Compose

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

## Demo local integrada (frontend + API + MySQL + Mailpit)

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

## Configuración productiva de referencia (`GTM-INFRA-008`)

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

## Ejecución local sin contenedor de API

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11' # ajusta a tu JDK 21
.\mvnw.cmd spring-boot:run
```

Flyway aplica el esquema y las migraciones al arrancar. El perfil de pruebas
versionado usa H2 en memoria; no contiene credenciales reales.

## Pruebas y cobertura

```powershell
.\mvnw.cmd clean verify -P integration-tests
```

- Incluye pruebas unitarias, de controlador, repositorio, seguridad e
  integración (sesión v2, recuperación/eliminación, sesiones, recordatorios,
  concurrencia, salud admin, rate limiting).
- `FlywayMigrationTest` valida V1-V10 contra MySQL real cuando se define
  `TEST_DB_URL` con motor MySQL y credenciales de prueba; el CI provisiona MySQL
  8.4.
- `ListQueriesIntegrationTest` verifica que el listado paginado con etiquetas
  usa un número acotado de sentencias SQL (`@BatchSize(100)` en `Tarea.etiquetas`).
- Línea base de rendimiento API/SQL/Web Vitals: [`docs/operations/performance-baseline.md`](docs/operations/performance-baseline.md).
- Reportes JaCoCo en `target/site/jacoco/index.html` y XML consolidado; el build
  falla si no se cumplen los umbrales.

## API y documentación

- Swagger UI: `http://localhost:2828/swagger`
- OpenAPI JSON: `http://localhost:2828/v3/api-docs`
- Contrato v2: [`docs/api/v2-contract.md`](docs/api/v2-contract.md)
- Arquitectura, modelo de datos y secuencias: [`docs/architecture/overview.md`](docs/architecture/overview.md)
- Decisiones de arquitectura: [`docs/adr/`](docs/adr/) ([índice de ADR](docs/adr/README.md))
- Fechas: la API v2 serializa instantes ISO-8601 UTC con `Z` y acepta `Z` u offsets; la conexión MySQL fuerza sesión UTC.
- Incidente histórico de secretos OAuth: [`docs/incidents/2026-12-14-oauth-release.md`](docs/incidents/2026-12-14-oauth-release.md)
- Backup y restauración verificada: [`docs/operations/backup-restore.md`](docs/operations/backup-restore.md)
- Política de seguridad: [`SECURITY.md`](SECURITY.md)
- Matriz de regresión de seguridad (`GTM-QA-007`): [`docs/security/regression-matrix.md`](docs/security/regression-matrix.md)
- Cadena de suministro, acciones e imágenes fijadas (`GTM-DEP-007`): [`docs/operations/supply-chain.md`](docs/operations/supply-chain.md)
- Revisión de herramientas/plugins (`GTM-DEP-006`): [`docs/operations/tooling.md`](docs/operations/tooling.md)
- Validación de release (`GTM-QA-008`): [`docs/operations/release-validation.md`](docs/operations/release-validation.md)
- Configuración productiva de referencia (`GTM-INFRA-008`): [`docs/operations/production-runbook.md`](docs/operations/production-runbook.md)

La API v1 (`/api/v1`) sigue disponible temporalmente para clientes Bearer; el
frontend usa `/api/v2` con cookies y CSRF.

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

No se editan migraciones aplicadas; cualquier cambio de esquema se añade como
migración incremental y se prueba sobre base vacía y actualizada.

## Contribución y gobernanza

- Guía de contribución: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- Código de conducta: [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md)
- Política de seguridad: [`SECURITY.md`](SECURITY.md)
- Guía para agentes de desarrollo: [`AGENTS.md`](AGENTS.md)
- Arquitectura y diagramas (`GTM-OSS-004`): [`docs/architecture/overview.md`](docs/architecture/overview.md)

## Licencia y autor

MIT - consulta [LICENSE](LICENSE).

Mantenedor: Jared Ch ([@JaredChR](https://github.com/JaredChR)).
