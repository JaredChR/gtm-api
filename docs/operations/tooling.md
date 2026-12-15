# Revisión de herramientas y plugins (`GTM-DEP-006`)

- Fecha: 2026-12-15
- Criterio: evitar versiones contradictorias y justificar actualizaciones
  mayores pendientes de la migración de plataforma (`GTM-DEP-004`).

## Versiones verificadas

| Herramienta | Versión | Decisión |
|---|---|---|
| Java / Spring Boot | 21 / 3.5.16 | Baseline aprobada; migración a Boot 4 se sigue en `GTM-DEP-004` |
| Maven Wrapper / Maven | 3.9.11 | Fijado en `.mvn/wrapper`; sin cambios |
| Surefire / Failsafe | 3.7.0 | Actualizado desde 3.2.2 de forma conjunta para evitar divergencia entre pruebas unitarias e integración |
| JaCoCo | 0.8.16 | Actualizado desde 0.8.11; umbrales 70 % líneas / 60 % ramas verificados |
| Flyway Maven plugin | 11.7.2 | Alineado con Flyway 11.x del BOM de Boot 3.5; actualización mayor a 13.x queda ligada a Boot 4 |
| Springdoc OpenAPI | 2.8.17 | Compatible con Boot 3.5; 3.x requiere Boot 4 |
| Maven Compiler / Boot plugin | Gestionados por el BOM | Sin versión redundante en `pom.xml` |
| Hadolint | v2.12.0 fijado por digest | La versión 2.16.1 añade reglas `DL3025`/`DL3066` sobre Dockerfiles existentes; se evaluará junto con su corrección en una tarea de endurecimiento posterior |

## Verificación tras actualizar Surefire/Failsafe/JaCoCo

- `.\mvnw.cmd clean verify -P integration-tests`: BUILD SUCCESS; 378 pruebas
  unitarias, 27 de integración, cobertura consolidada y JaCoCo OK.

## Riesgos y seguimiento

- Las PRs automáticas de Dependabot para Spring Boot 4, Springdoc 3, Flyway 13,
  Java 25 y actualizaciones mayores de acciones permanecen abiertas hasta
  validar compatibilidad y alcance en `GTM-DEP-004`/`GTM-DEP-005`/`GTM-DEP-007`.
