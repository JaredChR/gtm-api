# Índice de decisiones de arquitectura (ADR)

Todas las decisiones están en estado **Aceptado**. Cada ADR documenta
contexto, decisión y consecuencias; los cambios de una decisión aceptada se
registran en un ADR nuevo que la reemplace.

| ADR | Título | Fecha |
|---|---|---|
| [ADR-0001](0001-sesion-web-v2-cookies-csrf.md) | Sesión web v2 con cookies HttpOnly y CSRF | 2026-12-14 |
| [ADR-0002](0002-contrato-v2-coexistencia-v1.md) | Contrato v2 y coexistencia con v1 | 2026-12-14 |
| [ADR-0003](0003-adjuntos-privados-validacion.md) | Adjuntos privados con validación en servidor | 2026-12-14 |
| [ADR-0004](0004-recordatorios-internos-utc.md) | Recordatorios internos con programación UTC | 2026-12-14 |
| [ADR-0005](0005-control-optimista-tareas.md) | Control optimista en edición de tareas | 2026-12-14 |
| [ADR-0006](0006-oauth-v2-state-pkce-identidades.md) | OAuth v2 con state, PKCE e identidades externas | 2026-12-14 |
| [ADR-0007](0007-politica-temporal-global-utc.md) | Política temporal global en UTC | 2026-12-14 |
| [ADR-0008](0008-migracion-spring-boot-4.md) | Migración a Spring Boot 4.2 y Jackson 3 | 2026-12-15 |
| [ADR-0009](0009-codigos-de-error-estables.md) | Códigos de error estables y versión explícita en tareas | 2026-12-21 |
| [ADR-0010](0010-calendario-retirada-api-v1.md) | Calendario de retirada de la API v1 | 2026-12-21 |
| [ADR-0011](0011-sesiones-web.md) | Duración y revocación de sesiones web | 2026-12-21 |
| [ADR-0012](0012-retencion.md) | Retención de datos y limpieza de credenciales | 2026-12-21 |
| [ADR-0013](0013-navegadores-conocidos.md) | Navegadores conocidos y límite de login por cuenta | 2026-12-24 |
| [ADR-0014](0014-jwt-nimbus.md) | JWT con Nimbus en lugar de JJWT | 2027-01-01 |

La visión de componentes, datos y secuencias está en
[`docs/architecture/overview.md`](../architecture/overview.md).
