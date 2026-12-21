# Validación de release (`GTM-QA-008`)

- Fecha: 2026-12-21 (cifras medidas sobre `main` tras gtm-api#72 y gtm-frontend#81;
  actualizadas tras gtm-api#78/#85 y gtm-frontend#92)
- Estado: **publicada** como gtm-api v2.0.0 y gtm-frontend v1.0.0 el
  2026-12-21. Verificación manual de accesibilidad hecha ese mismo día sin
  incidencias. Sin despliegue público.
- Alcance: ambos repositorios (`gtm-api` y `gtm-frontend`) con base MySQL 8.4
  real y frontend standalone.

## Evidencia automatizada disponible

| Área | Comando / prueba | Resultado de referencia |
|---|---|---|
| Regresión backend | `.\mvnw.cmd clean verify -P integration-tests` | 388 pruebas unitarias, 30 de integración (incluye Flyway MySQL CI, seguridad, sesión/CSRF, OAuth, recordatorios, concurrencia con `version` explícita, códigos de error estables, contrato OpenAPI), JaCoCo OK; línea Spring Boot 4.2.0 / Jackson 3 / Hibernate 7.4 |
| Lint/tipos/unitarias frontend | `pnpm lint && pnpm exec tsc --noEmit && pnpm test` | 0 errores y 0 warnings ESLint; 51 archivos / 255 pruebas OK |
| Build frontend | `pnpm build` | Build Next.js standalone OK |
| E2E + accesibilidad automatizada | `pnpm test:e2e:stack` (también en CI `E2E`) | 18/18 pruebas OK: auth, tareas/etiquetas/recordatorios/calendario, perfil, seguridad, axe WCAG 2.2 AA, zoom 200 % y teclado en diálogos |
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

## Estado de los bloqueos de la primera release

1. **`GTM-QA-006` manual**: hecha el 2026-12-21 por el propietario con NVDA,
   zoom al 200 % y móvil real, sin incidencias (gtm-frontend#88). Detalle y
   límites en `gtm-frontend/docs/testing/accessibility-audit.md`.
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
   CycloneDX ya están integrados y verificados en PR. Secret scanning y push
   protection están habilitados por GitHub. La release v2.0.0 publica el JAR,
   su SBOM y `SHA256SUMS` con atestación de procedencia verificada
   (`gh attestation verify`).
4. **Despliegue** (sigue abierto, no bloquea la release): la configuración
   productiva de referencia está en `docs/operations/production-runbook.md`
   (`GTM-INFRA-008`); faltan proveedor, HTTPS real (`COOKIE_SECURE=true`) y
   claves reales de Turnstile/OAuth (gtm-api#80, `GTM-INFRA-009`). La retirada
   de v1 está fijada para el 2027-04-20 (ADR-0010).

## Repetición recomendada antes de etiquetar

1. Clonar ambos repositorios en ramas limpias desde `main`.
2. Ejecutar backend `clean verify -P integration-tests` y frontend
   `pnpm install --frozen-lockfile && pnpm lint && pnpm exec tsc --noEmit && pnpm test && pnpm build`.
3. Levantar la demo Compose aislada con variables de prueba y verificar
   `/api/health`, `/actuator/health`, login y versión Flyway 10.
4. Ejecutar `pnpm test:e2e:stack` y `scripts/verify-backup-restore.ps1`.
5. Si cambió la interfaz, repetir el recorrido manual de accesibilidad y
   registrar fecha, responsable y resultados.
