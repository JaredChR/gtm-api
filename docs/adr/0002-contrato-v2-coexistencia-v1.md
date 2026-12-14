# ADR-0002 — Contrato v2 y coexistencia con v1

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

Los controladores existentes exponen `/api/v1` con DTO y autenticación Bearer.
El frontend debe migrar sin romper consumidores v1 y el contrato debe ser fuente
de verdad para los adaptadores TypeScript.

## Decisión

- Exponer los recursos de negocio también bajo `/api/v2` reutilizando servicios
  y controladores, con sesión por cookie y CSRF.
- Mantener respuestas `ApiResponse`/`PageResponse`, códigos HTTP coherentes y
  errores sanitizados sin detalles internos.
- Documentar rutas, parámetros, validaciones, límites y ejemplos en
  `docs/api/v2-contract.md`.
- Añadir operaciones exclusivas v2: sesión/refresh/logout, CSRF, recuperación,
  restablecimiento, eliminación de cuenta, sesiones activas, calendario,
  recordatorios y salud administrativa.
- Retirar v1 solo mediante una release incompatible autorizada tras anunciar la
  ventana de migración.

## Consecuencias

- La deuda v1 se limita a mantenimiento temporal; las nuevas funciones no se
  duplican en v1 salvo compatibilidad explícita.
- Los cambios de contrato se reflejan en el documento y en pruebas de
  integración antes de consumirlos en el frontend.
