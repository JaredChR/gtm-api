# ADR-0006 — OAuth v2 con state, PKCE e identidades externas

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

El flujo OAuth v1 recibía `code` o `access_token` del cliente, generaba el
state en el navegador y vinculaba cuentas por correo sin verificación ni
registro de identidad externa estable. Eso permitía flujos CSRF, reutilización
de autorizaciones y posibles colisiones con cuentas locales.

## Decisión

- El backend genera `state`, binding de navegador y `code_verifier`; persiste
  hashes SHA-256 de state/binding, el verificador PKCE y el redirect URI en
  `oauth_authorization_states` con caducidad corta y consumo atómico.
- El frontend solo recibe la URL de autorización; el callback envía `code` y
  `state` con CSRF y la cookie HttpOnly de binding.
- Se exige PKCE S256, correo verificado del proveedor y subject inmutable.
- Las identidades se guardan en `identidades_oauth` con unicidad por
  `(provider, provider_subject)` y `(usuario_id, provider)`.
- Una cuenta local existente con el mismo correo no se vincula
  automáticamente: devuelve `409`; la vinculación solo se permite desde una
  sesión autenticada mediante `/oauth/{provider}/link/start`.
- Actualizado el 2026-12-26: completar la vinculación exige también el refresh
  activo de esa cuenta, porque un JWT vale hasta 15 minutos después de cerrar
  su sesión. `DELETE /api/v2/auth/identidades/{provider}` desvincula, y
  restablecer la contraseña por correo desvincula todos los proveedores: uno
  añadido por un intruso sobreviviría a la recuperación.

## Consecuencias

- El flujo v2 elimina el endpoint directo `/api/v2/auth/oauth/login`; v1 queda
  como legado en su ventana de migración.
- Se añade la migración V7 y limpieza de identidades/estados al eliminar cuenta.
- Las pruebas cubren PKCE, hashes, caducidad, reutilización, binding, provider
  incorrecto, colisión de correo y vinculación autenticada.
