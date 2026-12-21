# Cadena de suministro y reproducibilidad (`GTM-DEP-007` / `GTM-DEVOPS-003`)

- Fecha: 2026-12-18
- Decisión: fijar acciones de GitHub por SHA completo y bases de contenedor por
  digest, manteniendo comentarios legibles y actualización mediante Dependabot;
  incorporar controles automáticos de seguridad en CI (`GTM-DEVOPS-003`).

## Acciones fijadas

| Acción | Referencia fijada | Versión legible |
|---|---|---|
| `actions/checkout` | `11d5960a326750d5838078e36cf38b85af677262` | v4 |
| `actions/setup-java` | `cf277c60eb25467037889841efdb72551f06f6c3` | v4 |
| `actions/upload-artifact` | `ea165f8d65b6e75b540449e92b4886f43607fa02` | v4 |
| `github/codeql-action/init`, `autobuild`, `analyze`, `upload-sarif` | `536ab0cf61cdc964bbc218ac93b5274e7c297b2c` | v4.39.7 |
| `actions/dependency-review-action` | `bbc44d14a204704ccc493733616cd1e93a0321ec` | v5.0.1 |
| `aquasecurity/trivy-action` | `ed142fd0673e97e23eac54620cfb913e5ce36c25` | v0.36.0 (Trivy v0.77.0 fijado en `security.yml`) |

## Imágenes fijadas

| Uso | Referencia | Digest |
|---|---|---|
| Builder API | `eclipse-temurin:21-jdk` | `sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d` |
| Runtime API | `eclipse-temurin:21-jre` | `sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b` |
| MySQL local/CI | `mysql:8.4.13` | `sha256:32e5836cf9530d670b55a27114f647c7d6bca27efacb87b47f83b41e7362c378` |
| Mailpit local | `axllent/mailpit:v1.27` | `sha256:e22dce5b36f93c77082e204a3942fb6b283b7896e057458400a4c88344c3df68` |
| Lint Dockerfile | `hadolint/hadolint:v2.12.0` | `sha256:30a8fd2e785ab6176eed53f74769e04f125afb2f74a6c52aef7d463583b6d45e` |
| Frontend Dockerfile syntax | `docker/dockerfile:1` | `sha256:572cebbc2b15e6f84c077742952674889cb63cd5e9b80abdffcbe587b6f19183` |

Los Dockerfiles usan `imagen:tag@sha256:...` para conservar legibilidad y
verificar el contenido exacto. El CI ejecuta `hadolint` con la imagen fijada y
construye la imagen de la API en cada cambio.

### Endurecimiento del runtime (`GTM-DEVOPS-003`)

- La etapa runtime de la API ejecuta `apt-get upgrade` antes de instalar
  `curl`, para aplicar parches de seguridad de la distro base (corrige
  `CVE-2026-136270` en `libc6`/`libc-bin`/`locales`/`libc-gconv-modules-extra`,
  2.43-2ubuntu2.7 → 2.43-2ubuntu2.8). El digest de la imagen base sigue
  fijado; cada reconstrucción debe registrar su digest resultante.
- Se retira `/usr/bin/pebble` y `/var/lib/pebble` (servidor ACME de pruebas
  incluido en la imagen base, no usado por GTM), eliminando vulnerabilidades
  HIGH de Go stdlib detectadas por Trivy en ese binario.
- El runtime de la API conserva usuario no root `spring`, healthcheck y
  `JAVA_OPTS` con `MaxRAMPercentage`.
- Verificación local con Trivy v0.77.0 sobre la imagen reconstruida
  `gtm-api:devsec-test`: **0 vulnerabilidades HIGH/CRITICAL corregibles**
  (`ubuntu 26.04`, `app/app.jar` y `usr/bin/pebble`).

## Controles de seguridad en CI (`GTM-DEVOPS-003`)

| Workflow / job | Disparadores | Permisos del job | Qué hace |
|---|---|---|---|
| `codeql.yml` / `analyze` | push `main`, PR, cron semanal, manual | `actions: read`, `contents: read`, `packages: read`, `security-events: write` | CodeQL `java-kotlin` (`build-mode: autobuild`) y SARIF a Code Scanning |
| `security.yml` / `dependency-review` | solo PR | `contents: read`, `pull-requests: write` | Comprueba disponibilidad de Dependency Graph; si está activo ejecuta Dependency Review (`fail-on-severity: high`, resumen en fallo) |
| `security.yml` / `trivy-fs-sbom` | push `main`, PR, cron semanal, manual | `contents: read`, `security-events: write` | Calienta caché Maven, escanea FS (vuln CRITICAL/HIGH corregibles), sube SARIF `trivy-fs` y genera SBOM CycloneDX `sbom-api-fs` (artefacto 30 días) |
| `security.yml` / `trivy-image-sbom` | push `main`, PR, cron semanal, manual | `contents: read`, `security-events: write` | Construye la imagen, escanea vuln CRITICAL/HIGH corregibles, sube SARIF `trivy-image` y genera SBOM CycloneDX `sbom-api-image` (artefacto 30 días) |

- El workflow declara `permissions: contents: read` por defecto; la escritura
  de eventos de seguridad solo se concede a los jobs de escaneo.
- Los escaneos Trivy usan `scanners: vuln`, `ignore-unfixed: true`,
  `limit-severities-for-sarif: true` y `exit-code: "1"`, por lo que bloquean
  el job si aparecen vulnerabilidades HIGH/CRITICAL con parche disponible.
- El job `trivy-fs-sbom` ejecuta `./mvnw -B -q -DskipTests dependency:resolve`
  antes de Trivy para evitar consultas a Maven Central durante el análisis del
  `pom.xml` (sin caché local Trivy devolvía HTTP 429 y abortaba).
- Evidencia de PR #48 (rama `security/gtm-devops-003-security-controls`):
  `Analyze (java-kotlin)` pass, `trivy-fs-sbom` pass, `trivy-image-sbom` pass,
  `lint-test-build` pass, SonarCloud pass; artefactos `sbom-api-fs` (8 736 B) y
  `sbom-api-image` (48 816 B). Tras habilitar Dependency Graph y Dependabot
  security updates (2026-12-18), `/dependency-graph/sbom` responde HTTP 200 en
  ambos repositorios y `dependency-review` ejecuta la acción real en PRs
  (verificado también en `gtm-frontend` PR #56: sin vulnerabilidades nuevas
  ≥ high).

## Procedimiento de actualización

1. Revisar notas de versión y compatibilidad con runners/MySQL/JDK 21.
2. Resolver el nuevo SHA/digest con `git ls-remote` o
   `docker buildx imagetools inspect`.
3. Actualizar workflow/Dockerfile/compose conservando el comentario de versión.
4. Ejecutar pruebas unitarias/integración, build de imagen y smoke Compose;
   verificar los checks `CodeQL` y `Security` en el PR.
5. Dependabot (ecosistemas `docker`, `github-actions`, `maven`) propone cambios
   semanales; las actualizaciones mayores requieren validación explícita.

## Protección de `main` (`GTM-DEVOPS-004`)

- Fecha de activación: 2026-12-18.
- Ruleset `protect-main` (id `29966851`), `target: branch`,
  `enforcement: active`, condición `~DEFAULT_BRANCH`.
- PR obligatorio con 0 aprobaciones requeridas (mantenedor único), solo
  `squash merge`, descarte de revisiones obsoletas e hilos de revisión
  resueltos.
- Bloquea borrado y `non_fast_forward` (force-push); no exige rama actualizada
  antes de mergear (`strict_required_status_checks_policy: false`).
- Checks obligatorios: `lint-test-build`, `Analyze (java-kotlin)`,
  `trivy-fs-sbom`, `trivy-image-sbom` y `dependency-review`.
- Bypass: `RepositoryRole` Admin (`actor_id: 5`) con `always` para no bloquear
  al mantenedor único; usar solo en emergencias y documentar.
- Verificación: `gh api repos/JaredChR/gtm-api/rules/branches/main` devuelve las
  reglas activas y el ruleset figura `active`.

## Bloqueos externos y limitaciones residuales

- **Dependency Graph y Dependency Review**: activos desde 2026-12-18 (endpoint
  `/dependency-graph/sbom` HTTP 200 en ambos repositorios); `dependency-review`
  ejecuta la acción real en PRs. Dependabot security updates también está
  activo.
- **Triage de alertas** (2026-12-19): 0 alertas abiertas de Dependabot, Code
  Scanning y Secret Scanning en `gtm-api` y `gtm-frontend`. Las alertas del
  frontend se resolvieron con los PRs #51-#56 y #61; la alerta CodeQL de CSRF
  en la configuración de test del backend, con el PR #52. La revisión debe
  repetirse periódicamente. Secret scanning y push protection están habilitados
  por GitHub; los patrones no proveedor y validity checks están deshabilitados.
- **Versiones mayores**: Dependabot ignora los saltos mayores de Java
  (`eclipse-temurin`) y Flyway en backend, y de Node y `@types/node` en
  frontend. La imagen `maven` del builder queda fuera de Dependabot porque su
  etiqueta incluye el JDK como sufijo y se llegó a proponer Temurin 27 (#68);
  se actualiza a mano junto con el Maven Wrapper, manteniendo
  `*-eclipse-temurin-21` y su digest. Revisar estas reglas al planificar un salto de plataforma. Las
  mayores de GitHub Actions (`gtm-api` #26 y #29; `gtm-frontend` #39-#42)
  pasan los checks y esperan aprobación del propietario.
- **Descargas de Maven**: los workflows y el `Dockerfile` reintentan la descarga
  de la distribución ante fallos transitorios de Maven Central; no cubre los
  HTTP 429 al resolver dependencias.
- **SBOM**: se generan como artefactos temporales del workflow (retención 30
  días); no se firman ni publican como assets de release. La procedencia,
  atestaciones y publicación de artefactos corresponden a `GTM-DEVOPS-006`,
  que depende de la aprobación de `GTM-QA-008` y de autorización expresa.
- **Release**: el candidato sigue sin aprobar por `GTM-QA-006` manual,
  configuración remota y definición de despliegue; no se publicó
  tag, release ni imagen en registro externo.
- Los tags de imágenes usados en documentación histórica no se modifican.

## Cómo publicar una release (`GTM-DEVOPS-006`)

Requiere que el propietario haya aprobado el candidato (`GTM-QA-008`).

1. En un PR, subir la versión en `pom.xml` y convertir `[Unreleased]` de
   `CHANGELOG.md` en `[X.Y.Z] - fecha`.
2. Tras el merge, crear y subir el tag `vX.Y.Z` sobre ese commit de `main`
   cuando sus checks estén en verde.
3. `release.yml` comprueba tag, versión, changelog y checks, y crea una release
   en **borrador**. El JAR se inspecciona con `scripts/check_jar_secrets.py`, se acompaña de SBOM, `SHA256SUMS` y atestación de procedencia.
4. Revisar el borrador y publicarlo manualmente.

`workflow_dispatch` ejecuta un ensayo que no crea tag ni release.
