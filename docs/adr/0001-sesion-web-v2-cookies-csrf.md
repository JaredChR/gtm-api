# ADR-0001 — Sesión web v2 con cookies HttpOnly y CSRF

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

La API v1 transportaba tokens JWT y refresh en el cuerpo JSON, lo que induce al
SPA a almacenarlos en el navegador y dificulta la revocación y protección frente
a XSS/CSRF. El plan maestro aprobó una sesión web v2 con cookies administradas
por Spring Security, mismo origen y CSRF.

## Decisión

- Emitir `gtm_session` (JWT de acceso breve) y `gtm_refresh` (token opaco de 256
  bits) como cookies `HttpOnly`, `SameSite` configurable (`Lax` por defecto) y
  `Secure` activable por entorno (`Path=/api/v2/auth` para refresh).
- Persistir solo el hash SHA-256 del refresh; rotarlo en cada uso y revocar
  todas las sesiones activas si se reutiliza uno revocado.
- Proteger escrituras con `XSRF-TOKEN` legible y cabecera `X-XSRF-TOKEN`.
  Autenticar la cookie con un filtro dedicado (`CookieSessionAuthenticationFilter`)
  para que Spring Security no exima de CSRF las escrituras v2. La sesión es
  stateless por cookies propias, por lo que no se aplica la estrategia de
  autenticación de sesión por defecto (`NullAuthenticatedSessionStrategy`):
  las lecturas autenticadas no deben expirar la cookie CSRF del SPA.
- Exponer listado/revocación de sesiones propias y revocar sesiones al cambiar la
  contraseña o restablecerla.
- Mantener v1 con `Bearer` únicamente durante la ventana de migración.

## Consecuencias

- El frontend nunca guarda tokens en `localStorage`/`sessionStorage`.
- El access token sigue siendo stateless hasta expirar; la revocación efectiva
  ocurre en refresh y en las cookies del cliente.
- Se requiere interacción CSRF en todas las escrituras v2 y `credentials:
  "include"` en el cliente.
