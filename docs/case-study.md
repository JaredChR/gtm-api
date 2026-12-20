# GTM: caso de estudio (`GTM-DOC-002`)

> **Borrador.** Se publica como definitivo cuando el candidato de release
> (`GTM-QA-008`) esté aprobado. No describe un servicio en producción.

## Resumen para portafolio (`GTM-DOC-003`)

GTM es una agenda académica web: tareas, materias como etiquetas, subtareas,
adjuntos, calendario y recordatorios internos. Backend en Java 21 y Spring Boot,
frontend en Next.js, MySQL y API REST, en dos repositorios independientes con
demo local reproducible.

## Arquitectura

El navegador habla con Next.js y con la API en el mismo origen; la API aplica
autorización por propietario y persiste en MySQL con migraciones Flyway. Ver
[arquitectura](./architecture/overview.md) y las
[decisiones](./adr/README.md).

## Problemas y soluciones

| Problema | Solución | Evidencia |
|---|---|---|
| Tokens manejados por el cliente web | Cookies `HttpOnly`, CSRF y refresh rotativo | [ADR-0001](./adr/0001-sesion-web-v2-cookies-csrf.md) |
| La cookie CSRF expiraba tras lecturas autenticadas | Estrategia de sesión nula para no rotar el token | PR #39 |
| Fechas dependientes de la zona del servidor | UTC en persistencia y transporte | [ADR-0007](./adr/0007-politica-temporal-global-utc.md) |
| Ediciones concurrentes que se pisaban | Versión optimista y respuesta `409` | [ADR-0005](./adr/0005-control-optimista-tareas.md) |
| Consultas N+1: las sentencias crecían con la página (28 con 20 tareas y 108 con 100, contando el control transaccional) | Carga de etiquetas en lotes: quedan 3 y 4 sentencias de datos (medida sin control transaccional) | PR #40 |
| Secretos empaquetados en un JAR publicado | Retirada del artefacto y verificación del JAR en CI | [incidente](./incidents/2026-12-14-oauth-release.md) |

## Calidad y operación

- Pruebas unitarias e integración con MySQL real; E2E con Playwright y axe en
  ES/EN y temas claro y oscuro.
- CI con CodeQL, revisión de dependencias, Trivy, SBOM y `main` protegida.
- Línea base local (Docker, 10 000 tareas sintéticas, 2026-12-15): p95 de
  44,8 ms al listar 20 tareas. No es una medición de producción. Detalle en el
  [baseline](./operations/performance-baseline.md).

## Límites actuales

- Sin despliegue público ni proveedor elegido.
- La verificación manual de accesibilidad (lector de pantalla, zoom, móvil
  real) está pendiente: no se declara conformidad WCAG.
- La revocación de las credenciales OAuth expuestas está pendiente.
- El límite de peticiones es en memoria, por instancia.
