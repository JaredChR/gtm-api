# Política de seguridad — GTM API

## Reporte responsable

No publiques vulnerabilidades ni credenciales en issues, pull requests o
discusiones. Contacta de forma privada al mantenedor en
`https://github.com/JaredChR` indicando versión, impacto y pasos mínimos de
reproducción sin incluir datos de usuarios ni secretos reales.

## Prácticas del proyecto

- Los secretos viven exclusivamente en variables de entorno o archivos locales
  ignorados por Git; nunca en `application.properties`, imágenes o JAR.
- Turnstile falla cerrado si está habilitado sin clave.
- La API v2 usa cookies HttpOnly, CSRF y refresh tokens hasheados con rotación.
- Los adjuntos se validan por tipo, extensión, contenido y tamaño y solo se
  descargan mediante autorización de propietario.
- Las dependencias y alertas se revisan mediante Dependabot/CodeQL/Trivy en CI.

Consulta el plan maestro (`H:/GTM/gtm-production-readiness-master-plan.md`) para
los controles y riesgos residuales.
