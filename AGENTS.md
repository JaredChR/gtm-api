# Guía para agentes de desarrollo - GTM API

Esta guía permite trabajar directamente desde `gtm-api` sin depender del
workspace padre. Cuando el repositorio forme parte de `H:/GTM`, prevalecen las
instrucciones del `AGENTS.md` central y el plan maestro
(`H:/GTM/gtm-production-readiness-master-plan.md`).

## Contexto

GTM API es el backend REST de una agenda académica personal. Usa Java 21,
Spring Boot 4.2 (Web MVC, Validation, Security 7, OAuth2 Resource Server,
Actuator, Mail), Jackson 3, Hibernate 7.4, MySQL 8.4, Flyway 12 y Springdoc
3.2. Expone la API v2 con cookies `HttpOnly` + CSRF y mantiene la API v1 con
Bearer durante la ventana de migración.

## Estructura

```text
src/main/java/io/github/jaredmcc4/gtm/
├── config/       # Seguridad, CORS, OpenAPI, Jackson UTC, carga de archivos
├── controller/   # Endpoints REST, filtros, correlación y rate limit
├── domain/       # Entidades JPA y enums
├── dto/          # DTO de entrada/salida y filtros
├── exception/    # Excepciones y GlobalExceptionHandler
├── mapper/       # Transformaciones entidad <-> DTO
├── repository/   # Repositorios JPA y consultas Criteria
├── services/     # Reglas de negocio y sesiones
└── util/, validator/
src/main/resources/db/migration/ # V1..V10; no editar migraciones aplicadas
docs/                            # ADR, API v2, operaciones y seguridad
```

Conserva `controller -> services -> repository -> domain`. Los DTO y mappers
delimitan la interfaz HTTP; no expongas entidades JPA. Inyecta por constructor
y delimita transacciones en servicios (`readOnly` para lecturas).

## Comandos de referencia (PowerShell)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11' # adapta al JDK 21 local
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd clean verify -P integration-tests
.\mvnw.cmd spring-boot:run
docker compose up --build -d --wait
Invoke-RestMethod http://localhost:2828/actuator/health
```

No uses `ddl-auto=update`. No borres volúmenes, bases de datos ni información
existente sin autorización.

## Flujo obligatorio

1. Comprueba rama, `git status`, `git diff` y `git diff --cached`; preserva
   cambios ajenos.
2. Trabaja en una rama corta desde `main` actualizada y usa Conventional
   Commits. No hagas push directo a `main` ni reescribas historial público.
3. Antes de modificar comportamiento, añade una prueba que reproduzca el
   defecto o demuestre el requisito.
4. Mantén sincronizados contrato, DTO, migraciones, pruebas y documentación.
5. Ejecuta `.\mvnw.cmd clean verify -P integration-tests` y, si aplica, la
   pila E2E desde `../gtm-frontend`.
6. Al terminar, revisa el diff, informa resultados reales, limitaciones y
   riesgos residuales.

Commits y pushes requieren autorización explícita del propietario o de la
tarea en curso. Los cambios incompatibles de API, licencias, dependencias
mayores o despliegues también requieren aprobación.

## Reglas de dominio y seguridad

- Instantes siempre en UTC; la API serializa `LocalDateTime` como ISO-8601 con
  `Z` y acepta `Z`, offset o naive UTC (ADR-0007).
- Fechas y tokens de sesión/recuperación/OAuth se persisten en UTC.
- Verifica identidad, rol y propiedad de cada recurso; los errores no deben
  filtrar hashes, tokens ni rutas internas.
- Cookies v2 `HttpOnly`; CSRF activo en escrituras v2 (`XSRF-TOKEN` /
  `X-XSRF-TOKEN`), sin usar la sesión HTTP para expirar el token CSRF.
- Adjuntos privados fuera de estáticos: valida MIME, extensión, firma binaria
  y tamaño; compensa archivos si falla la persistencia.
- Nunca registres correos, títulos de tareas, credenciales ni tokens.
- Los DTO PATCH distinguen campos ausentes de nulos; conserva el control
  optimista (`version`) de tareas.

## Pruebas

JUnit Jupiter, Mockito, Spring Boot Test, Spring Security Test, AssertJ y
JaCoCo. La integración real con MySQL se activa con `TEST_DB_URL` y
credenciales de prueba; `FlywayMigrationTest` valida V1..V10 y
`ListQueriesIntegrationTest` vigila consultas N+1. Umbrales JaCoCo: 70 % de
líneas y 60 % de ramas.

## Documentación

- Arquitectura, datos y secuencias: `docs/architecture/overview.md`.
- Decisiones: `docs/adr/` (índice en `docs/adr/README.md`). Documenta con un
  ADR nuevo las decisiones duraderas.
- Contrato: `docs/api/v2-contract.md`.
- Operación y release: `docs/operations/`, `docs/security/regression-matrix.md`.
- Contribución y gobernanza: `CONTRIBUTING.md`, `SECURITY.md`,
  `CODE_OF_CONDUCT.md`.
- Nunca incluyas secretos ni `.env` en commits, ejemplos o logs.
