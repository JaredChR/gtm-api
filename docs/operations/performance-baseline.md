# Baseline de rendimiento API y SQL (`GTM-QA-005`)

- Fecha de referencia: 2026-12-15
- Medicion reproducible desde el repositorio hermano `gtm-frontend`:
  `pnpm test:perf:stack` (`scripts/perf-baseline.mjs`).
- Entorno local Docker: MySQL 8.4.13, API Java 21 (Temurin 21.0.13.1),
  frontend Next.js standalone, Node 24, Chromium headless; pool JDBC por
  defecto (`DB_POOL_MAX_SIZE=10`, `DB_POOL_MIN_IDLE=2`). Cifras de laboratorio
  local, no de produccion.

## Fixtures sinteticos

- 100 usuarios (`perf-%@example.com`), 100 tareas por usuario (10 000 tareas).
- 500 etiquetas, 10 000 relaciones tarea-etiqueta, 6 666 subtareas, 2 000
  recordatorios; 3 adjuntos privados del usuario benchmark (1 KB, 256 KB, 1 MB).
- Distribucion de prioridades, estados (pendiente/completada/cancelada),
  vencimientos pasados/futuros, etiquetas en tareas pares, subtareas cada 3
  tareas y recordatorios cada 5 tareas.

## Resultados (200 solicitudes por operacion, concurrencia 10)

| Operacion | Errores | p50 (ms) | p95 (ms) | p99 (ms) | Objetivo p95 | Estado |
|---|---:|---:|---:|---:|---:|---|
| `GET /api/v2/tareas?page=0&size=20` | 0 | 29.9 | 44.8 | 58.9 | < 300 ms | cumple |
| `GET /api/v2/tareas/{id}` | 0 | 22.2 | 35.6 | 44.3 | < 250 ms | cumple |
| `POST /api/v2/tareas` | 0 | 32.8 | 52.4 | 59.7 | < 500 ms | cumple |

Tasa de error inesperado: 0.00 % en las tres operaciones (objetivo < 1 %).

## Consultas SQL de datos por solicitud

Medidas con `mysql.general_log` (excluyendo `SET`, `COMMIT`, `autocommit` y
metadatos del cliente MySQL):

| Operacion | Sentencias DML/SELECT de datos |
|---|---:|
| `GET /api/v2/tareas?page=0&size=20` | 3 |
| `GET /api/v2/tareas?page=0&size=100` | 4 |
| `GET /api/v2/tareas/{id}` | 2 |
| `POST /api/v2/tareas` | 2 |

Antes de `GTM-QA-005` el listado con etiquetas hacia N+1 (28 sentencias totales
con `size=20` y 108 con `size=100`, incluyendo control transaccional). Se
anadio `@BatchSize(size = 100)` en `Tarea.etiquetas` y la prueba de regresion
`ListQueriesIntegrationTest` exige un maximo acotado de sentencias preparadas.

## Adjuntos (excluidos de objetivos ordinarios)

- Subidas de 1 KB, 256 KB y 1 MB mediante API: 47.9 ms, 28.6 ms y 38 ms en la
  corrida de referencia; no se usan para el objetivo ordinario de endpoints.

## Web Vitals (referencia desde frontend)

El mismo script mide `/`, `/auth/login`, `/dashboard` y `/tareas` en Chromium
headless (mediana de 3 cargas). Resultados y limitaciones detallados en
`gtm-frontend/docs/testing/performance-baseline.md`; alli se registra el
hallazgo de CLS 0.159 en `/tareas` como insumo de `GTM-FE-016`.
