# ADR-0010 - Calendario de retirada de la API v1

- Estado: Aceptado
- Fecha: 2026-12-21
- Complementa: [ADR-0008](0008-migracion-spring-boot-4.md)

## Contexto

- `/api/v1` (Bearer) se publicó en las releases 1.x y convive con `/api/v2`
  (cookies `HttpOnly` + CSRF). La API 2.0.0 es la primera versión pública con v2.
- El único consumidor conocido, `gtm-frontend`, usa solo v2. Pueden existir
  clientes externos no identificados que usen v1.
- Mantener dos modelos de autenticación duplica superficie de ataque: v1 queda
  exenta de CSRF en `SecurityConfig` y sus tokens viajan en el cuerpo.

## Decisión

| Hito | Fecha |
|---|---|
| Deprecación anunciada (API 2.0.0) | 2026-12-21 |
| Retirada de `/api/v1/**` (`Sunset`) | 2027-04-20 |

- Desde esta fecha, toda respuesta de `/api/v1/**` (incluidos 401, 403, 429 y
  errores) incluye `Deprecation: @1797811200` (RFC 9745),
  `Sunset: Tue, 20 Apr 2027 00:00:00 GMT` (RFC 8594) y un `Link` con
  `rel="deprecation"` hacia la [guía de migración](../api/v1-migration.md).
  Lo emite `ApiV1DeprecationFilter`; v2 no cambia.
- El plazo es de unos cuatro meses: el proyecto no tiene consumidores externos
  conocidos y la guía de migración cubre todos los endpoints.
- La retirada se publicará en una release mayor (3.0.0) que elimine los
  controladores v1, la exención de CSRF de `/api/v1/**` y el filtro de
  deprecación. Esa release requiere aprobación del propietario; la fecha del
  `Sunset` es un compromiso de no retirar antes, no una retirada automática.
- Si aparece un consumidor externo, la fecha puede ampliarse (nunca adelantarse)
  mediante un ADR que sustituya a este.

## Consecuencias

- Los clientes pueden detectar la deprecación de forma automática.
- Las fechas son constantes de código: cambiarlas exige una nueva release.
- Tras el `Sunset`, v1 seguirá respondiendo hasta que se publique la release
  mayor; la cabecera pasará a describir una fecha ya vencida.
