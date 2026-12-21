# Contribuir a GTM API

Gracias por tu interés en GTM API. Este documento resume el proceso para
proponer cambios, ejecutar las verificaciones y abrir un pull request.

## Antes de empezar

- Para vulnerabilidades o credenciales expuestas, sigue
  [`SECURITY.md`](SECURITY.md); no abras un issue público con datos sensibles.
- Respeta el [`CÓDIGO DE CONDUCTA`](CODE_OF_CONDUCT.md).
- Si trabajas dentro del workspace `H:/GTM`, lee el `AGENTS.md` central y el
  plan maestro antes de cambios significativos.
- Busca issues o PRs existentes para evitar trabajo duplicado.

## Entorno de desarrollo

Requisitos:

- JDK 21.
- Docker y Docker Compose (MySQL 8.4 y Mailpit opcional).
- Git. El proyecto incluye Maven Wrapper (`mvnw` / `mvnw.cmd`); no necesitas
  instalar Maven.

```powershell
Copy-Item .env.example .env
# Edita .env con valores locales; nunca lo confirmes en Git
docker compose up --build -d --wait
Invoke-RestMethod http://localhost:2828/actuator/health
```

Alternativa sin contenedor de API:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.11' # ajusta a tu JDK 21
.\mvnw.cmd spring-boot:run
```

## Flujo de trabajo

1. Actualiza `main` y crea una rama corta desde ella:
   `feature/<id>-descripcion`, `fix/<id>-descripcion`,
   `docs/<id>-descripcion`, `chore/<id>-descripcion` o
   `security/<id>-descripcion`.
2. Haz cambios pequeños y coherentes con el alcance del PR.
3. Para cambios de comportamiento, escribe primero una prueba que reproduzca
   el defecto o demuestre el requisito.
4. Ejecuta las verificaciones correspondientes.
5. Abre un PR a `main` con objetivo, tarea `GTM-*`, pruebas ejecutadas,
   riesgos y rollback. Se prefiere squash merge y checks verdes.
6. No hagas push directo a `main` ni reescribas historial público sin
   autorización.

Usa Conventional Commits:

```text
feat: ...
fix: ...
refactor: ...
test: ...
docs: ...
chore: ...
build: ...
ci: ...
perf: ...
security: ...
```

Ejemplos:

```text
fix(auth): conservar cookie CSRF entre lecturas autenticadas
chore(deps): migrar a Spring Boot 4.2 y Jackson 3
test(security): cubrir aislamiento entre cuentas
```

No mezcles actualizaciones de dependencias, refactorizaciones y
funcionalidades independientes en un mismo commit.

## Convenciones técnicas

- Java 21 y UTF-8. Clases y conceptos de dominio en español; términos
  técnicos según las convenciones existentes.
- Conserva la estructura `controller -> services -> repository -> domain`.
  Los controladores gestionan HTTP, los servicios las reglas de negocio y los
  repositorios el acceso a datos.
- Separa DTO de creación, modificación y respuesta; no expongas entidades JPA
  en la API. Usa Bean Validation en los límites de entrada.
- Delimita transacciones en servicios (`readOnly` para consultas) y mantén
  las llamadas HTTP externas fuera de transacciones largas.
- No edites migraciones Flyway aplicadas: crea migraciones incrementales y
  pruébalas sobre base vacía y actualizada. `ddl-auto=update` no se usa.
- Fechas e instantes en UTC según `docs/adr/0007-politica-temporal-global-utc.md`;
  la API serializa ISO-8601 UTC con sufijo `Z`.
- Usa la terminología y códigos de error documentados en
  `docs/api/v2-contract.md`; no filtres hashes, tokens ni rutas internas.
- No registres correos, títulos de tareas, credenciales ni tokens en logs.

## Pruebas y verificación

```powershell
.\mvnw.cmd clean verify -P integration-tests
```

La suite incluye pruebas unitarias, de controlador, repositorio, seguridad e
integración; JaCoCo exige al menos 70 % de líneas y 60 % de ramas. El CI
ejecuta además hadolint y construye la imagen Docker. Si añades una
dependencia, justifica su necesidad y revisa compatibilidad con el BOM de
Spring Boot y con Jackson 3.

## Documentación y decisiones

- Actualiza README, contrato o documentación operativa afectada.
- `README.md` (inglés, principal) y `README.es.md` (español) se mantienen
  sincronizados: cualquier cambio en uno debe reflejarse en el otro dentro del
  mismo PR.
- Las decisiones duraderas (arquitectura, seguridad, datos, contrato) se
  documentan como ADR numerado en `docs/adr/`; consulta el
  [índice de ADR](docs/adr/README.md).
- La visión de componentes, datos y secuencias está en
  `docs/architecture/overview.md`.

## Seguridad

- Nunca incluyas secretos, tokens reales, `.env` ni datos de usuarios en
  commits, PRs, logs o documentación.
- Verifica identidad, rol y propiedad de cada recurso en el backend.
- Mantén cookies `HttpOnly`, CSRF en escrituras v2, validación de adjuntos y
  límites de abuso.
- No ejecutes pruebas intrusivas contra sistemas externos.

## Licencia

Al contribuir aceptas que tu aportación se distribuya bajo la licencia MIT de
este repositorio (`LICENSE`).
