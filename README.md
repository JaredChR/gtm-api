**English** · [Español](README.es.md)

# GTM API — Modern Task Manager

REST backend for GTM (*Gestor de Tareas Moderno*), an academic planner for
students, built with **Java 21**, **Spring Boot 4.2.0**, **MySQL 8.4**,
**Flyway** and **Spring Security**. It exposes the v2 web API based on
`HttpOnly` cookies + CSRF and keeps the `Bearer`-based v1 API available during
the migration window.

The web interface lives in the companion repository
[JaredChR/gtm-frontend](https://github.com/JaredChR/gtm-frontend) (Next.js).

## Project status

- **First public release: [v2.0.0](https://github.com/JaredChR/gtm-api/releases/tag/v2.0.0)**
  (2026-12-21), paired with gtm-frontend v1.0.0. Evidence in
  [`docs/operations/release-validation.md`](docs/operations/release-validation.md)
  (`GTM-QA-008`).
- **Accessibility:** automated checks (axe, keyboard, reflow, 200 % zoom) run in
  the frontend CI, and a manual pass with NVDA, 200 % zoom and a real mobile
  device found no issues (`GTM-QA-006`). This is not a WCAG conformance
  certification.
- **API v1 is deprecated** and scheduled for retirement on 2027-04-20 (ADR-0010).
- **No public deployment.** No hosting provider has been contracted; only a
  reference production configuration exists (see [Reference production configuration](#reference-production-configuration-gtm-infra-008)).

## Screenshots

This repository contains no screenshots. Visual evidence of the application is
kept in the frontend repository:
[gtm-frontend/docs/presentation](https://github.com/JaredChR/gtm-frontend/tree/main/docs/presentation).

## Current features

- **v2 web session**: login/sign-up/logout, `gtm_session` and `gtm_refresh`
  cookies (`HttpOnly`, configurable `SameSite`, `Secure` over HTTPS), CSRF via
  `XSRF-TOKEN`/`X-XSRF-TOKEN`, opaque SHA-256-hashed refresh tokens with
  rotation and full revocation on reuse.
- **Optional OAuth (Google/GitHub)**: server-managed flow with single-use
  `state`, PKCE S256, browser binding, and linking to an existing account only
  from an authenticated session (ADR-0006).
- **Account and profile**: profile (`GET/PUT /api/v2/usuarios/perfil`),
  password change with session revocation, listing/revoking your own sessions,
  password recovery with a single-use token (30 min by default) and account
  deletion that cleans up data, attachments and sessions.
- **Tasks**: CRUD with partial PATCH, `etiquetasIds`, combined filters (status,
  priority, label, text, time range), validated pagination/sorting, calendar
  range, upcoming due dates, statistics and optimistic locking (optional
  `version`; `409` conflict with `codigo: CONCURRENT_MODIFICATION`).
- **Subtasks and labels** per user with ownership isolation.
- **Private attachments** per task: stored outside static resources, 8 MB limit
  (8,000,000 bytes), MIME/extension/binary-signature validation, authorized
  download and compensation on errors.
- **Internal reminders** per task: scheduled in UTC, periodic processor with a
  single notification (`PENDIENTE → NOTIFICADO`), cancellation on closed tasks
  and mark-as-read. No emails are sent.
- **Administration**: sanitized `GET /api/v2/admin/health`, `ADMIN` role only.
- **Hardening**: Turnstile fails closed when enabled without a secret,
  authentication abuse limits, outbound HTTP timeouts, `X-Request-Id` header
  with log correlation, and PII/secret sanitization.
- Uniform responses (`ApiResponse`/`PageResponse`), centralized errors with a
  stable `codigo` (ADR-0009) and OpenAPI documentation (Springdoc).

## Architecture

Layered Spring Boot application `controller → services → repository → domain`,
with DTOs and mappers at the HTTP boundary. Flyway manages the MySQL schema and
Hibernate validates it. In development the frontend (`http://localhost:3000`)
calls `http://localhost:2828/api/v2` with restricted CORS; in production a
same-origin TLS reverse proxy is recommended.

- Components, data model and sequences:
  [`docs/architecture/overview.md`](docs/architecture/overview.md) (`GTM-OSS-004`).
- Architecture decisions: [ADR index](docs/adr/README.md).

Domain classes and concepts are named in Spanish (for example `Tarea`,
`Etiqueta`, `Recordatorio`), as are the API resource paths.

```text
src/main/java/io/github/jaredmcc4/gtm/
├── config/       # Security, CORS, OpenAPI, HTTP, file upload
├── controller/   # REST controllers, filters, correlation and HTTP handling
├── domain/       # JPA entities and enums
├── dto/          # Input/output DTOs and filters
├── exception/    # Exceptions and GlobalExceptionHandler
├── mapper/       # Entity ↔ DTO mapping
├── repository/   # JPA repositories and Criteria queries
├── services/     # Business rules and sessions
└── util/, validator/
src/main/resources/
├── application.properties
└── db/migration/ # V1..V11 (never edit applied migrations)
docs/
├── api/          # v2 contract and v1 migration guide
├── adr/          # Architecture decision records
├── architecture/ # Overview and diagrams
├── incidents/    # Documented incidents
├── operations/   # Release, backup, performance, production, supply chain
└── security/     # Security regression matrix
scripts/          # Demo launcher and helper checks
```

## Tech stack

Versions as declared in [`pom.xml`](pom.xml) and the Compose files:

- Java 21, Spring Boot 4.2.0 (Web MVC, Validation, Security 7, OAuth2 Resource
  Server/Client, Actuator, Mail), Jackson 3 and Springdoc OpenAPI 3.3.0.
- Spring Data JPA + Hibernate 7.4, MySQL 8.4, Flyway 12.11.0.
- Nimbus JOSE JWT 10.11.1 for JWTs (`jjwt-api` 0.13.0 only decodes `JWT_KEY`).
- JUnit 5, Mockito, Spring Boot Test, Spring Security Test, AssertJ, H2 (test
  profile) and JaCoCo 0.8.16 (thresholds: 70 % lines / 60 % branches).
- Multi-stage Docker build and Docker Compose (MySQL 8.4 + optional Mailpit).

## Requirements

- JDK 21.
- Docker and Docker Compose (MySQL 8.4 and Mailpit).
- Git. The project ships the Maven Wrapper (`mvnw` / `mvnw.cmd`); you don't
  need to install Maven.
- Node.js, only for the integrated demo launcher (`scripts/demo-up.mjs`).

## Installation

```powershell
git clone https://github.com/JaredChR/gtm-api.git
cd gtm-api
Copy-Item .env.example .env
# Edit .env with local values; never commit it
```

For the integrated demo, also clone
[gtm-frontend](https://github.com/JaredChR/gtm-frontend) as a sibling directory
(for example `H:/GTM/gtm-api` and `H:/GTM/gtm-frontend`).

## Configuration

No secrets are versioned. Copy `.env.example` to `.env` (ignored by Git) and
set local values:

| Variable | Purpose |
|---|---|
| `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_ROOT_PASSWORD` | Local database and Compose credentials |
| `JWT_KEY` | HMAC-SHA256 secret (≥ 32 bytes, ideally random Base64) |
| `CORS_ALLOWED_ORIGINS` | Frontend origin (default `http://localhost:3000`) |
| `UPLOAD_DIR` | Private attachments directory |
| `SERVER_PORT`, `APP_TIME_ZONE` | API port (2828) and application time zone (`UTC`) |
| `COOKIE_SECURE`, `COOKIE_SAME_SITE`, `REFRESH_TOKEN_DAYS` | Cookie/session policy |
| `APP_RETENTION_CRON` | Credential cleanup at 03:30 UTC daily; `-` disables it. Review [ADR-0012](docs/adr/0012-retencion.md) before upgrading. Operators must expire backups within 30 days. |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM`, `APP_WEB_URL`, `PASSWORD_RESET_EXPIRATION_MINUTES` | Password recovery via Mailpit/SMTP. `MAIL_HOST`/`MAIL_PORT` apply when the API runs on the host; under Docker Compose the API uses the `mailpit` service unless `COMPOSE_MAIL_HOST`/`COMPOSE_MAIL_PORT` are set |
| `RATE_LIMIT_*`, `HTTP_*_TIMEOUT_SECONDS` | Authentication and write limits and outbound timeouts |
| `LIMIT_TASKS_PER_DAY`, `LIMIT_LABELS_PER_USER`, `LIMIT_ATTACHMENTS_PER_TASK` | Creation caps: 30, 30 and 10 by default |
| `TURNSTILE_ENABLED`, `TURNSTILE_SECRET_KEY` | CAPTCHA; locally you can use the official test key |
| `GOOGLE_*`, `GITHUB_*`, `OAUTH_STATE_EXPIRATION_MINUTES` | Optional OAuth in development |
| `FRONTEND_PORT`, `NEXT_PUBLIC_*` | Integrated demo only (`docker-compose.demo.yml`); public build values; empty OAuth client IDs fall back to `GOOGLE_CLIENT_ID`/`GITHUB_CLIENT_ID` |

Variables are resolved from the environment or `.env`; with Docker Compose only
the variables listed explicitly under the `api` service `environment` are
passed through. Host-published ports can be changed with `APP_PORT` (2828),
`MYSQL_PORT` (3307) and `MAILPIT_UI_PORT` (8025).

## Running

### Docker Compose

```powershell
Copy-Item .env.example .env
# Edit .env with local values; never commit it
docker compose config -q
docker compose up --build -d --wait
docker compose ps
Invoke-RestMethod http://localhost:2828/actuator/health
```

- API: `http://localhost:2828` (ports are published on `127.0.0.1` only).
- Mailpit UI (local mailbox): `http://localhost:8025`.
- The `db_data` and `uploads` volumes keep data across restarts. Do not delete
  them without authorization and a backup.

### Integrated local demo (frontend + API + MySQL + Mailpit)

With both repositories cloned as siblings (`H:/GTM/gtm-api` and
`H:/GTM/gtm-frontend`), the backend ships an additional Compose file that
builds the frontend without coupling the repositories:

```powershell
# From gtm-api, with a local .env configured
node scripts/demo-up.mjs
# Use the frontend URL printed by the launcher (e.g. 3001 if 3000 is busy)
Invoke-RestMethod http://localhost:3001/api/health
Invoke-RestMethod http://localhost:2828/actuator/health
```

- The launcher checks the preferred `FRONTEND_PORT` (3000 by default) and, if
  it is busy, uses the next free one (3001, 3002, etc.) without stopping other
  services. It also adjusts `NEXT_PUBLIC_APP_URL`, `CORS_ALLOWED_ORIGINS`,
  `APP_WEB_URL` and the OAuth redirect URIs consistently, and prints the final
  application URL.
- Web app: `http://localhost:3000` (or the alternative port reported).
- API: `http://localhost:2828`; Mailpit: `http://localhost:8025`.
- The `NEXT_PUBLIC_*` variables in the Compose file are public build arguments;
  never put secrets in them.
- If an alternative port is used and OAuth is enabled, the redirect URIs with
  that port must be authorized at the provider.
- Compose can also be run directly
  (`docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d --wait`);
  in that case, for a different frontend port, adjust `FRONTEND_PORT`,
  `NEXT_PUBLIC_APP_URL`, `APP_WEB_URL`, `CORS_ALLOWED_ORIGINS` and the OAuth
  redirect URIs consistently.
- `docker-compose.demo.yml` uses `../gtm-frontend` as its build context; each
  repository keeps its own independent execution and Dockerfile.

### Local run without the API container

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11' # adjust to your JDK 21
.\mvnw.cmd spring-boot:run
```

Flyway applies the schema and migrations on startup. The versioned test profile
uses in-memory H2 and contains no real credentials.

### Reference production configuration (`GTM-INFRA-008`)

No hosting provider has been contracted and nothing has been publicly deployed.
The reference configuration for a future authorized deployment is in
[`docs/operations/production-runbook.md`](docs/operations/production-runbook.md),
together with [`docker-compose.prod.yml`](docker-compose.prod.yml) (images
pinned by digest, internal network with no public MySQL, resource limits and
log rotation) and the sanitized template
[`docs/operations/production.env.example`](docs/operations/production.env.example).
It covers the `prod` profile, `Secure` cookies, a same-origin TLS proxy,
backups, logs, verification and rollback. The actual deployment belongs to
`GTM-INFRA-009` and requires authorization.

## Tests and coverage

```powershell
.\mvnw.cmd clean verify -P integration-tests
```

- Reference figures (2026-12-21, per
  [`release-validation.md`](docs/operations/release-validation.md)):
  **388 unit tests and 29 integration tests**, JaCoCo OK.
- Covers unit, controller, repository, security and integration tests (v2
  session, OAuth, recovery/deletion, sessions, reminders, concurrency, stable
  error codes, OpenAPI contract, admin health, rate limiting).
- `FlywayMigrationTest` validates V1-V11 against a real MySQL instance when
  `TEST_DB_URL` points to a MySQL engine with test credentials; CI provisions
  MySQL 8.4.
- `ListQueriesIntegrationTest` checks that the paginated listing with labels
  issues a bounded number of SQL statements (`@BatchSize(100)` on
  `Tarea.etiquetas`).
- API/SQL/Web Vitals performance baseline: [`docs/operations/performance-baseline.md`](docs/operations/performance-baseline.md).
- Verified backup and restore: [`docs/operations/backup-restore.md`](docs/operations/backup-restore.md)
  (`scripts/verify-backup-restore.ps1`).
- JaCoCo reports in `target/site/jacoco/index.html` plus a merged XML; the
  build fails if the thresholds are not met.

## API contract and documentation

- v2 contract: [`docs/api/v2-contract.md`](docs/api/v2-contract.md)
- Migrating from v1: [`docs/api/v1-migration.md`](docs/api/v1-migration.md)
- Swagger UI: `http://localhost:2828/swagger`
- OpenAPI JSON: `http://localhost:2828/v3/api-docs`
- Application errors include a stable `codigo` field (for example
  `VALIDATION_ERROR`, `CONCURRENT_MODIFICATION`, `RATE_LIMITED`) that clients
  should use to branch and translate; `message` is informational only
  ([ADR-0009](docs/adr/0009-codigos-de-error-estables.md)).
- Dates: the v2 API serializes ISO-8601 UTC instants with `Z` and accepts `Z`
  or offsets; the MySQL connection forces a UTC session (ADR-0007).

The v1 API (`/api/v1`) is **deprecated since 2026-12-21 and scheduled for
retirement on 2027-04-20** (ADR-0010). It stays available for Bearer clients
until then; every v1 response carries `Deprecation`, `Sunset` and a `Link` to
the [migration guide](docs/api/v1-migration.md). The frontend already uses
`/api/v2` with cookies and CSRF.

Operations documentation:

- Release validation (`GTM-QA-008`): [`docs/operations/release-validation.md`](docs/operations/release-validation.md)
- Reference production configuration (`GTM-INFRA-008`): [`docs/operations/production-runbook.md`](docs/operations/production-runbook.md)
- Supply chain, pinned actions and images (`GTM-DEP-007`): [`docs/operations/supply-chain.md`](docs/operations/supply-chain.md)
- Tooling/plugin review (`GTM-DEP-006`): [`docs/operations/tooling.md`](docs/operations/tooling.md)
- Changelog: [`CHANGELOG.md`](CHANGELOG.md)
- Case study: [`docs/case-study.md`](docs/case-study.md)

Most documents under `docs/` are written in Spanish.

## Migrations

- `V1__create_initial_schema.sql`: initial schema.
- `V2__seed_initial_data.sql`: roles and historical admin account.
- `V3__harden_seed_and_indexes.sql`: disables the seeded admin account and
  consolidates composite indexes.
- `V4__password_reset_tokens.sql`: hashed recovery tokens.
- `V5__recordatorios.sql`: internal reminders.
- `V6__task_version.sql`: `version` column for optimistic locking.
- `V7__oauth_identities_and_states.sql`: OAuth identities and PKCE states.
- `V8__oauth_state_hash_varchar.sql`: aligns OAuth hashes with the JPA mapping.
- `V9__password_reset_token_hash_varchar.sql`: aligns the recovery `token_hash` with the JPA mapping.
- `V10__temporal_policy_utc.sql`: documents the global UTC time policy in the schema (ADR-0007).
- `V11__session_lifetime.sql`: tracks web session start across refreshes. Access lasts up to 15 minutes, with 14 idle days, 30 days overall and ten web sessions per account ([ADR-0011](docs/adr/0011-sesiones-web.md)).

Applied migrations are never edited; any schema change is added as an
incremental migration and tested against both an empty and an upgraded
database.

## Security

- Security policy and vulnerability reporting: [`SECURITY.md`](SECURITY.md).
  Do not open public issues containing sensitive data.
- The v2 API uses server-managed `HttpOnly` cookies and CSRF protection on
  writes; tokens are never stored in `localStorage` or `sessionStorage`
  ([ADR-0001](docs/adr/0001-sesion-web-v2-cookies-csrf.md)).
- Security regression matrix (`GTM-QA-007`): [`docs/security/regression-matrix.md`](docs/security/regression-matrix.md)
- Historical OAuth secrets incident: [`docs/incidents/2026-12-14-oauth-release.md`](docs/incidents/2026-12-14-oauth-release.md)

## Contributing and governance

- Contribution guide: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- Code of conduct: [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md)
- Security policy: [`SECURITY.md`](SECURITY.md)
- Guide for development agents: [`AGENTS.md`](AGENTS.md)

### Keeping translations in sync

`README.md` (English, primary) and `README.es.md` (Spanish) must describe the
same content. Any change to one of them must be mirrored in the other in the
same pull request.

## Roadmap

See [`ROADMAP.md`](ROADMAP.md).

## Related project

- Frontend (Next.js): [JaredChR/gtm-frontend](https://github.com/JaredChR/gtm-frontend)

## License and author

MIT - see [LICENSE](LICENSE). Third-party licenses are inventoried in
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

Maintainer: Jared Ch ([@JaredChR](https://github.com/JaredChR)).
