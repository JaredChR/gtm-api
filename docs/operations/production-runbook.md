# Runbook de configuración productiva (`GTM-INFRA-008`)

- Fecha: 2026-12-15
- Estado: **configuración de referencia preparada y validada sintácticamente**.
  No se ha contratado proveedor, no hay dominio/TLS reales y no se ha
  desplegado nada; el despliegue público corresponde a `GTM-INFRA-009` y
  requiere autorización.
- Alcance: `gtm-api` (API, MySQL, adjuntos, respaldo, proxy) y coordinación con
  `gtm-frontend` (imagen standalone, variables públicas, HSTS).

## 1. Artefactos incluidos

| Archivo | Uso |
|---|---|
| `src/main/resources/application-prod.properties` | Perfil `prod` sin secretos: cookies `Secure`, perfil Flyway seguro, encabezados de proxy, SMTP con STARTTLS obligatorio y salud sin detalles |
| `docker-compose.prod.yml` | Compose de referencia con imágenes por digest, red interna, límites de CPU/memoria y rotación de logs |
| `compose.web-base.yml` | Base común de API y frontend. Distribuir junto al archivo Compose elegido. |
| `docker-compose.managed.yml` | [Variante con MySQL externo](managed-mysql.md), con verificación TLS de identidad y límites para una VM pequeña |
| `docs/operations/production.env.example` | Plantilla sanitizada de variables; copiar fuera de Git |
| `docs/operations/backup-restore.md` | Procedimiento y prueba aislada de respaldo/restauración |
| `docs/operations/production-deployment.md` (en `gtm-frontend`) | Build inmutable del frontend, proxy de mismo origen y rollback del cliente |

## 2. Perfil y variables

Activar `SPRING_PROFILES_ACTIVE=prod`. El perfil fija por defecto:

- `app.cookies.secure=true` (`COOKIE_SECURE` puede sobrescribirlo solo de forma
  explícita para una prueba local).
- `spring.flyway.baseline-on-migrate=false` y `spring.flyway.clean-disabled=true`.
- `server.forward-headers-strategy=native` detrás de un proxy confiable. `framework`
  da prioridad a `Forwarded`, que Caddy reenvía tal como la escribe el cliente y
  permitía evadir el límite por IP.
- `spring.mail.properties.mail.smtp.auth/starttls=true` y STARTTLS requerido.
- `management.endpoint.health.show-details=never`; el panel `ADMIN` usa el bean
  `HealthEndpoint` sanitizado de `AdminHealthController`.

Variables obligatorias (ver plantilla completa):

- Imágenes inmutables: `GTM_API_IMAGE`, `GTM_FRONTEND_IMAGE` por digest.
- Datos: `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `DB_ROOT_PASSWORD`.
- Aplicación: `JWT_KEY` (≥ 32 bytes aleatorios), `APP_WEB_URL`,
  `CORS_ALLOWED_ORIGINS` (mismo origen HTTPS del frontend).
- Turnstile: `TURNSTILE_SECRET_KEY` real; `TURNSTILE_ENABLED=true` falla cerrado
  si falta.
- Correo: `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` con SMTP
  autenticado y STARTTLS.
- OAuth opcional: configurar `*_CLIENT_ID`, `*_CLIENT_SECRET` y
  `*_REDIRECT_URI` HTTPS juntos, o dejar el proveedor vacío.

No imprimir el contenido del archivo de entorno en logs, consolas compartidas
ni tickets. El archivo debe vivir fuera del repositorio con permisos `600`.

## 3. HTTPS, proxy inverso y mismo origen

Arquitectura objetivo en el host: proxy inverso con TLS (80→443) delante de dos
puertos ligados solo a `127.0.0.1`:

| Ruta pública | Destino | Notas |
|---|---|---|
| `https://<dominio>/` | `127.0.0.1:3000` (frontend) | Incluye `/api/health` del frontend |
| `https://<dominio>/api/v2/*` | `127.0.0.1:2828` (API) | Conservar la ruta `/api/v2/...` |
| `https://<dominio>/actuator/*`, `/swagger`, `/v3/api-docs` | No público | Monitorizar salud desde el host/red interna |

Importante: `/api/health` pertenece al frontend y no debe enviarse a la API. El
proxy debe enviar `Host`, `X-Forwarded-For`, `X-Forwarded-Proto` y
`X-Forwarded-Host`, redirigir HTTP a HTTPS y emitir HSTS una sola vez.
En Caddy, `>` reemplaza la cabecera tras recibir la respuesta de la aplicación.
Descartar `Forwarded` del cliente en el borde. Ejemplo mínimo de Caddy
(adaptar dominio y rutas; no se distribuye binario ni imagen nueva):

```caddyfile
gtm.example.com {
    encode zstd gzip
    request_header -Forwarded
    handle /api/v2/* {
        reverse_proxy 127.0.0.1:2828
    }
    handle {
        reverse_proxy 127.0.0.1:3000
    }
    header {
        >Strict-Transport-Security "max-age=31536000; includeSubDomains"
    }
}
```

Configuración coherente esperada:

- Frontend construido con `NEXT_PUBLIC_API_BASE_URL=https://<dominio>/api/v2`,
  `NEXT_PUBLIC_APP_URL=https://<dominio>`, `NEXT_PUBLIC_APP_ENV=production` y
  site key real de Turnstile (la clave de prueba se rechaza en `production`).
  Con OAuth, también los client ID públicos (sección 3.1).
- Backend con `APP_WEB_URL=https://<dominio>`, `CORS_ALLOWED_ORIGINS=https://<dominio>`,
  `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=Lax`, `TURNSTILE_ENABLED=true` y
  redirect URIs HTTPS si OAuth está activo.
- Firewall del host: permitir solo 80/443 públicos; MySQL y los puertos
  3000/2828 escuchan únicamente en loopback o red interna de Docker.

### 3.1. OAuth con Google y GitHub (opcional)

Usar un cliente OAuth distinto para producción y para desarrollo local, de modo
que cada entorno tenga su propio secreto.

| Entorno | Callback de Google | Callback de GitHub |
|---|---|---|
| Local | `http://localhost:3000/auth/callback/google` | `http://localhost:3000/auth/callback/github` |
| Producción | `https://<dominio>/auth/callback/google` | `https://<dominio>/auth/callback/github` |

La URL debe coincidir exactamente, incluido el puerto. Si el lanzador de la demo
elige otro puerto, registrar también ese.

- **Google:** [Google Auth Platform](https://console.cloud.google.com/auth/clients),
  cliente de tipo «Web application», campo *Authorized redirect URIs*. No se
  necesitan orígenes JavaScript. En estado *Testing* solo entran los usuarios de
  prueba; para producción, publicar la aplicación y registrar el dominio en
  *Branding*.
- **GitHub:** [OAuth apps](https://github.com/settings/developers). Añadir la URL
  como *callback URL* (se admiten hasta 10) y dejar desactivado *wildcard matching*.

El backend recibe `*_CLIENT_ID`, `*_CLIENT_SECRET` y `*_REDIRECT_URI`. La imagen
del frontend necesita además `NEXT_PUBLIC_GOOGLE_CLIENT_ID` y
`NEXT_PUBLIC_GITHUB_CLIENT_ID` **al construirse**; sin ellos no aparecen los
botones. Nunca pasar un client secret al frontend.

## 4. Recursos y límites

`docker-compose.prod.yml` parte de límites conservadores de referencia:
`api` 1 CPU/1024 MB, `frontend` 0.5 CPU/512 MB y `mysql` 1 CPU/1024 MB. La JVM
ya usa `-XX:MaxRAMPercentage=75.0` en la imagen. Son valores iniciales para un
host de 4 GB que **deben ajustarse con mediciones** (el baseline de rendimiento
está en `gtm-frontend/docs/testing/performance-baseline.md`; una instancia de
4 GB no se declara suficiente sin probar carga real). Vuelve a validar
`docker stats`, errores OOM y latencias; `DB_POOL_MAX_SIZE` se mantiene en 10
salvo medición contraria.

No publicar los puertos de MySQL. Los volúmenes `db_data` y `uploads` deben
persistir y respaldarse juntos; no borrarlos sin autorización.

## 5. Logs y observabilidad

- `docker-compose.prod.yml` configura `json-file` con `max-size=10m` y
  `max-file=5` por servicio para rotación local.
- La API escribe a stdout con formato que incluye `[requestId]`
  (`X-Request-Id`); está prohibido registrar correos, títulos de tareas,
  contraseñas, tokens o cuerpos de solicitudes.
- El proxy debe registrar accesos sin encabezados de autorización, cookies ni
  query strings sensibles, con rotación propia.
- Reenviar logs a un colector externo y definir retención según la política de
  privacidad; la política de retención global sigue pendiente de definición.
- Monitorización básica mínima: comprobación HTTPS externa de `/api/health`,
  healthchecks de Compose (`/actuator/health` de la API en red interna),
  espacio libre en disco/volúmenes y fallos de respaldo. Alertas a cargo del
  proveedor futuro.

## 6. Respaldos y restauración

Procedimiento detallado y prueba aislada en `docs/operations/backup-restore.md`.
Para producción:

1. Respaldar **antes de cada migración o actualización** con la aplicación sin
   escrituras en curso o usando una transacción consistente:
   `mysqldump --single-transaction --routines --triggers --databases "$MYSQL_DATABASE"`.
2. Archivar el volumen `uploads` en el mismo instante lógico y registrar
   checksums SHA-256 de ambos artefactos.
3. Copiar el respaldo fuera del host (almacenamiento cifrado con acceso
   restringido); los respaldos contienen datos personales y adjuntos privados.
4. Definir frecuencia, retención y responsable según la política del
   propietario; verificar periódicamente una restauración completa en un
   entorno aislado (como hace `scripts/verify-backup-restore.ps1`).
5. No versionar respaldos ni copiarlos a servicios externos sin autorización;
   no restaurar directamente sobre la base en uso.

## 7. Despliegue y verificación

1. Construir y publicar imágenes inmutables en el registro autorizado; anotar
   los digests. El frontend se construye con los `NEXT_PUBLIC_*` definitivos
   (son tiempo de build). No usar builds locales sin digest en producción.
2. Preparar el archivo de entorno fuera de Git y el proxy TLS.
3. Validar la configuración sin levantar servicios:
   `docker compose -f docker-compose.prod.yml --env-file <env-prod> config -q`.
4. Levantar en el host autorizado:
   `docker compose -f docker-compose.prod.yml --env-file <env-prod> up -d --wait`.
5. Verificar: `docker compose ps` sano; `/api/health` HTTPS 200;
   `/actuator/health` solo interno/loopback; `SELECT` de versión en
   `flyway_schema_history` (V10 aplicada); login con cookies `Secure`,
   `HttpOnly`, `SameSite=Lax`; CSRF en escritura; carga/descarga de adjunto;
   recuperación de contraseña por SMTP real; bloqueo de rutas privadas sin
   sesión; ausencia de secretos en `docker inspect`/imágenes/logs.
6. No exponer `/swagger` ni `/v3/api-docs` públicamente sin decisión expresa
   (el contrato se valida en CI).

## 8. Rotación de secretos y mantenimiento

- Rotar `JWT_KEY` invalida las sesiones activas (los refresh tokens persisten
  hasta su revocación/expiración): planificar ventana y forzar re-login.
- Rotar contraseñas de MySQL/SMTP/Turnstile/OAuth en el gestor de secretos y
  reiniciar los servicios afectados; nunca registrar valores.
- Actualizar imágenes por digest verificado tras CI/escaneo; mantener parches
  de Node 24 LTS, JDK 21 y MySQL 8.4; no mezclar actualizaciones mayores sin
  validación del plan.
- Renovación automática del certificado TLS y prueba de restauración periódica.

## 9. Rollback de producción

1. Registrar versiones y digests desplegados antes del cambio.
2. Respaldar datos antes de migraciones; desplegar versiones compatibles con el
   esquema.
3. Verificar disponibilidad y ejecutar smoke tests (sección 7).
4. Si falla, volver a los digests anteriores de `api`/`frontend` sin restaurar
   la base salvo que sea imprescindible; las migraciones Flyway son
   incrementales y no se editan.
5. Si se requiere restauración de datos, hacerlo con autorización, ventana de
   mantenimiento y validación previa en entorno aislado; documentar el
   incidente y las acciones.

## 10. Pendientes antes de un despliegue real (`GTM-INFRA-009`)

- Proveedor/host, dominio, DNS y certificados TLS reales (no contratados).
- Registro de imágenes y publicación de artefactos con SBOM/atestaciones
  (requiere `GTM-DEVOPS-006` y autorización).
- Secretos reales, SMTP, Turnstile y OAuth configurados por el propietario.
- Política de retención de datos/respaldos y destino externo de backup.
- Monitorización/alertas y prueba de carga que dimensionen los límites.
- Validación manual de accesibilidad (`GTM-QA-006`) antes de aprobar un release
  público.
