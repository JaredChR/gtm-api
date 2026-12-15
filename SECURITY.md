# Política de seguridad - GTM API

## Reporte responsable

No publiques vulnerabilidades ni credenciales en issues, pull requests o
discusiones. Contacta de forma privada al mantenedor en
`https://github.com/JaredChR` indicando versión, impacto y pasos mínimos de
reproducción sin incluir datos de usuarios ni secretos reales.

Si encuentras una credencial o token expuesto, no lo reutilices ni lo
redistribuyas: indica únicamente el tipo de secreto, el archivo o endpoint
afectado y el alcance estimado.

## Versiones soportadas

La línea activa es `main` en la rama de desarrollo vigente y la última
versión estable publicada, si existe. Las versiones históricas y etiquetas
anteriores no reciben parches de seguridad.

## Prácticas del proyecto

- Los secretos viven exclusivamente en variables de entorno o archivos locales
  ignorados por Git; nunca en `application.properties`, imágenes o JAR.
- Turnstile falla cerrado si está habilitado sin clave.
- La API v2 usa cookies HttpOnly, CSRF y refresh tokens hasheados con rotación.
- Los adjuntos se validan por tipo, extensión, contenido y tamaño y solo se
  descargan mediante autorización de propietario.
- Las dependencias y alertas se revisan mediante Dependabot/CodeQL/Trivy en CI.
- Los logs evitan correos, títulos de tareas, credenciales y tokens; las
  respuestas no exponen hashes ni rutas internas.

## Alcance

Aplica al backend de GTM (API REST, configuración, Docker, migraciones,
integraciones OAuth/Turnstile/correo). Las vulnerabilidades del cliente web y
de sus cabeceras deben reportarse también al repositorio
[`gtm-frontend`](https://github.com/JaredChR/gtm-frontend).

Consulta el plan maestro (`H:/GTM/gtm-production-readiness-master-plan.md`) para
los controles y riesgos residuales.
