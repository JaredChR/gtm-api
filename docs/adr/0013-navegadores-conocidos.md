# ADR-0013 - Navegadores conocidos y límite de login por cuenta

Aceptado · 2026-12-24 · GTM-SEC-012 · Complementa [ADR-0011](0011-sesiones-web.md).

## Contexto

El tope de 30 intentos de login cada 15 minutos por cuenta frena un ataque
repartido entre muchas IP, pero cualquiera que conozca un correo podía agotarlo
y dejar fuera a su titular.

## Decisión

- Al iniciar o renovar una sesión, v2 entrega la cookie `gtm_device` (180 días,
  `HttpOnly`, `Path=/api/v2/auth`). Contiene un vencimiento y una firma HMAC
  ligada al correo de la cuenta. No incluye el correo ni da acceso.
- Los logins con una cookie válida para esa cuenta usan un cupo aparte, del
  mismo tamaño y común a todos sus navegadores conocidos. No es un cupo por
  cookie: así, renovar la cookie no concede más intentos.
- Restablecer la contraseña con el enlace del correo también la entrega, para
  poder entrar desde un navegador nuevo durante un ataque.
- Cerrar sesión la conserva; eliminar la cuenta la borra.

Es la idea de las *device cookies* de OWASP, sin tabla ni estado nuevos.

## Consecuencias

- Un navegador nuevo sigue afectado mientras dura el ataque. Puede entrar con
  Google o GitHub, o restablecer la contraseña.
- Quien use un equipo compartido donde entró el titular puede gastar el cupo de
  sus navegadores conocidos. No obtiene acceso.
- Una cuenta admite como máximo 60 intentos por ventana en lugar de 30, y los 30
  adicionales exigen una cookie emitida para ella.
- Cambiar `JWT_KEY` invalida las cookies; se emiten de nuevo al entrar.
- El límite por IP no cambia.
