# Revisión de herramientas y plugins (`GTM-DEP-006` / `GTM-DEP-004`)

- Fecha: 2026-12-15
- Criterio: evitar versiones contradictorias y justificar actualizaciones
  mayores. La plataforma backend ya está en Spring Boot 4.2.0 (`GTM-DEP-004`).

## Versiones verificadas

| Herramienta | Versión | Decisión |
|---|---|---|
| Java / Spring Boot | 21 / 4.2.0 | Migración completada en `GTM-DEP-004`; Spring Framework 7.1, Spring Security 7.2 y Jackson 3.1 |
| Maven Wrapper / Maven | 3.10.3 | Fijado en `.mvn/wrapper` y en la imagen builder del `Dockerfile`; mantener ambas versiones alineadas |
| Surefire / Failsafe | 3.7.0 | Actualizado desde 3.2.2 de forma conjunta para evitar divergencia entre pruebas unitarias e integración |
| JaCoCo | 0.8.16 | Actualizado desde 0.8.11; umbrales 70 % líneas / 60 % ramas verificados |
| Flyway | 12.11.0 | Alineado con el BOM de Boot 4.2; `spring-boot-starter-flyway` aporta la auto-configuración y el plugin Maven usa la misma versión |
| Springdoc OpenAPI | 3.2.1 | Requerido por Boot 4; el contrato `/v3/api-docs` se mantiene validado por `OpenApiContractIntegrationTest` |
| Hibernate ORM | 7.4.15.Final | Gestionado por el BOM de Boot 4 |
| Maven Compiler / Boot plugin | Gestionados por el BOM | Sin versión redundante en `pom.xml` |
| Hadolint | v2.12.0 fijado por digest | La versión 2.16.1 añade reglas `DL3025`/`DL3066` sobre Dockerfiles existentes; se evaluará junto con su corrección en una tarea de endurecimiento posterior |

## Verificación tras migrar a Spring Boot 4.2.0

- `.\mvnw.cmd clean verify -P integration-tests`: BUILD SUCCESS; 378 pruebas
  unitarias, 28 de integración, cobertura consolidada y JaCoCo OK.
- `pnpm test:e2e:stack` desde `gtm-frontend` contra el backend Boot 4:
  11/11 pruebas E2E, accesibilidad automatizada y seguridad OK.

## Riesgos y seguimiento

- Las PRs automáticas de Dependabot para Spring Boot 4, Springdoc 3, Flyway,
  Java 25 y actualizaciones mayores de acciones permanecen abiertas hasta
  validar compatibilidad y alcance; las actualizaciones de parche de Boot 4.x
  deben mantenerse dentro de la línea 4.
- Se descartó la convivencia temporal con Jackson 2 (`spring-boot-jackson2`);
  toda la aplicación usa Jackson 3 (`tools.jackson`), conservando las
  anotaciones `com.fasterxml.jackson.annotation` y el contrato JSON existente.
