# Validación de release (`GTM-QA-008`)

- Fecha: 2026-12-21 (cifras medidas sobre `main` tras gtm-api#72 y gtm-frontend#81)
- Estado: **candidato no aprobado todavía**; quedan verificaciones manuales y
  acciones externas documentadas abajo.
- Alcance: ambos repositorios (`gtm-api` y `gtm-frontend`) con base MySQL 8.4
  real y frontend standalone.

## Evidencia automatizada disponible

| Área | Comando / prueba | Resultado de referencia |
|---|---|---|
| Regresión backend | `.\mvnw.cmd clean verify -P integration-tests` | 388 pruebas unitarias, 29 de integración (incluye Flyway MySQL CI, seguridad, sesión/CSRF, OAuth, recordatorios, concurrencia con `version` explícita, códigos de error estables, contrato OpenAPI), JaCoCo OK; línea Spring Boot 4.2.0 / Jackson 3 / Hibernate 7.4 |
| Lint/tipos/unitarias frontend | `pnpm lint && pnpm exec tsc --noEmit && pnpm test` | 0 errores y 0 warnings ESLint; 51 archivos / 255 pruebas OK |
| Build frontend | `pnpm build` | Build Next.js standalone OK |
| E2E + accesibilidad automatizada | `pnpm test:e2e:stack` (también en CI `E2E`) | 16/16 pruebas OK: auth, tareas/etiquetas/recordatorios/calendario, perfil, seguridad y axe WCAG 2.2 AA |
| Contrato v2 | `OpenApiContractIntegrationTest` | `/v3/api-docs` expone recursos v2 principales sin hashes/secretos |
| Backup y restauración | `pwsh -NoProfile -File scripts/verify-backup-restore.ps1` | OK, 13 tablas restauradas y checksums coincidentes |
| Rendimiento | `pnpm test:perf:stack` desde frontend | Baseline API/SQL/Web Vitals en `docs/testing/performance-baseline.md`; N+1 corregido y SQL acotado |
| Seguridad | `docs/security/regression-matrix.md` + `SecurityRegressionIntegrationTest` | Aislamiento entre cuentas, sesión/CSRF, archivos y configuración verificados |
| Controles CI (`GTM-DEVOPS-003`, PR #48) | workflows `CodeQL` y `Security` | `Analyze (java-kotlin)` pass; `trivy-fs-sbom` pass (SBOM `sbom-api-fs`); `trivy-image-sbom` pass (SBOM `sbom-api-image`, 0 HIGH/CRITICAL corregibles); `dependency-review` ejecuta la acción real con Dependency Graph activo (HTTP 200) en PRs; Dependabot security updates activo (0 alertas abiertas en backend) |
| Cadena de suministro | `docs/operations/supply-chain.md` | Acciones por SHA y bases/imágenes por digest; hadolint en CI |
| Demo Compose | `docker compose -f docker-compose.yml -f docker-compose.demo.yml up --build -d --wait` | Health frontend/backend, login 200, Flyway V10 y sesión MySQL UTC (+00:00) comprobados en entorno aislado |

La ejecución local de cada comando y sus resultados quedan registrados en los
PRs/commits de cada tarea; el CI de ambos repositorios ejecuta las suites
principales en cada push/PR.

## Bloqueos antes de aprobar release

1. **`GTM-QA-006` manual**: falta verificación con NVDA en Windows, zoom de texto
   al 200 %/navegador, dispositivo móvil real y revisión de lectores de pantalla
   (la parte axe/teclado/reflow 320 px ya está automatizada).
2. **`GTM-SEC-001`**: cerrado el 2026-12-20 (JAR `v1.1.0` retirado, credenciales
   rotadas según el propietario y verificación del artefacto en CI).
3. **Configuración remota**: la protección de `main` está activa mediante el
   ruleset `protect-main` (id `29966851`, activado el 2026-12-18: PR
   obligatorio, solo squash, hilos resueltos, borrado y force-push bloqueados,
   checks `lint-test-build`, `Analyze (java-kotlin)`, `trivy-fs-sbom`,
   `trivy-image-sbom` y `dependency-review`, bypass del rol Admin).
   Dependency Graph y Dependency Review están activos (HTTP 200; acción real
   verificada en PR), y Dependabot security updates está habilitado. Al
   2026-12-19 no hay alertas abiertas de Dependabot, Code Scanning ni Secret
   Scanning en ninguno de los dos repositorios.
   CodeQL, Trivy FS/imagen con bloqueo HIGH/CRITICAL corregibles y SBOM
   CycloneDX ya están integrados y verificados en PR; los SBOM son artefactos
   temporales de CI (30 días), no assets publicados. Secret scanning y push
   protection están habilitados por GitHub. La procedencia, atestaciones y
   publicación de artefactos dependen de `GTM-DEVOPS-006`/`GTM-QA-008`.
4. **Despliegue**: la configuración productiva de referencia está preparada en
   `docs/operations/production-runbook.md` (`GTM-INFRA-008`), pero proveedor de
   producción, HTTPS real (`COOKIE_SECURE=true`), claves reales de
   Turnstile/OAuth opcional y calendario de retirada de API v1 no están
   definidos; no se desplegó, no se publicó release ni tag (`GTM-INFRA-009`).

## Repetición recomendada antes de etiquetar

1. Clonar ambos repositorios en ramas limpias desde `main`.
2. Ejecutar backend `clean verify -P integration-tests` y frontend
   `pnpm install --frozen-lockfile && pnpm lint && pnpm exec tsc --noEmit && pnpm test && pnpm build`.
3. Levantar la demo Compose aislada con variables de prueba y verificar
   `/api/health`, `/actuator/health`, login y versión Flyway 10.
4. Ejecutar `pnpm test:e2e:stack` y `scripts/verify-backup-restore.ps1`.
5. Completar la lista manual de accesibilidad y registrar fecha, responsable y
   resultados antes de aprobar el candidato.
