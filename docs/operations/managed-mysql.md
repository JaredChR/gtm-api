# GTM-INFRA-009: una VM con MySQL administrado

Referencia para una demostración académica. Se validó en un piloto de 48 h
en Azure for Students (México Central) con una VM Ubuntu 24.04 x64
B2ats v2 (1 GiB), Docker Compose y MySQL Flexible Server 8.4 B1ms de 20 GiB
con acceso privado. Los datos fueron sintéticos y el grupo se programó para
eliminarse al vencer el piloto. Quedan pendientes SMTP real, Turnstile real,
la restauración de respaldos en Azure, la estabilidad durante todo el piloto
y la confirmación de cargos y bonificaciones.

## Antes de reservar

1. Consultar en la suscripción las regiones permitidas y la disponibilidad
   de **ambos** servicios. La cuota de vCPU por sí sola no garantiza una VM.
   Para Azure for Students se evaluaron Ubuntu 24.04 x64 B2ats v2 (1 GiB) y
   MySQL Flexible Server 8.4 B1ms (20 GiB) en México Central. Evitar instancias
   de reserva, alta disponibilidad y redundancia geográfica para este ensayo.
2. Verificar la cobertura y vigencia individual de las 750 horas mensuales
   por servicio, disco de SO, almacenamiento y copias. Presupuestar aparte
   IPv4 pública estándar, IOPS, tráfico, almacenamiento de adjuntos, respaldo
   externo y correo. Confirmar que el total cabe en los créditos restantes.
   Las alertas de presupuesto no limitan el gasto. Conservar el límite de
   crédito y no convertir la suscripción en pago por uso.
3. Usar un grupo de recursos exclusivo. Configurar una IP estática con un
   nombre DNS estable y salida explícita a Internet. Permitir 80/443 y
   restringir SSH a la IP del operador con autenticación por clave. No
   publicar MySQL en el puerto público de la VM.
4. Para una VM y MySQL en la misma región, preferir **acceso privado**: una
   subred dedicada delegada en `Microsoft.DBforMySQL/flexibleServers` y una
   zona DNS privada `*.private.mysql.database.azure.com` enlazada a la VNet.
   En el piloto, un servidor con acceso público funcionó brevemente desde la
   VM y luego su FQDN dejó de resolver (`NXDOMAIN` en la zona autoritativa)
   y el puerto 3306 dejó de responder; alternar `publicNetworkAccess` no lo
   corrigió. El servidor privado resolvió el FQDN oficial dentro de la VNet
   y aceptó `VERIFY_IDENTITY`. Si se elige acceso público, validar DNS y
   conectividad antes de continuar y no usar la regla global de servicios
   Azure.

## Configuración

- Crear la base `gtm` vacía en `utf8mb4`, con una cuenta limitada a esa
  base y permisos para las migraciones Flyway. Confirmar la compatibilidad
  de las migraciones y el acceso con `--ssl-mode=VERIFY_IDENTITY` desde la VM.
  Usar el FQDN oficial del servidor. No desactivar la verificación si falla.
  En el piloto, Flyway aplicó V1–V11 y el truststore de Eclipse Temurin
  validó el certificado de Azure sin configuración adicional.
- Copiar `compose.web-base.yml` y `docker-compose.managed.yml` al mismo
  directorio. Preparar `/etc/gtm/gtm.env` con permisos 600 a partir de
  `production.env.example`. Definir `GTM_MYSQL_HOST`, `DB_NAME`, `DB_USERNAME`
  y `DB_PASSWORD`; omitir `DB_ROOT_PASSWORD`. No copiar datos de la demo.
- Seguir el [runbook](production-runbook.md#3-https-proxy-inverso-y-mismo-origen)
  para Caddy, HTTPS, HSTS, cookies Secure y CSRF. Usar el mismo origen en
  el build de Next.js, CORS y la URL de recuperación. Configurar claves
  Turnstile reales y `NEXT_PUBLIC_APP_ENV=production`; reservar las claves
  oficiales de prueba y `staging` para un piloto sintético cerrado.
- Con SMTP autenticado real, mantener el healthcheck de correo de Actuator.
  Si un piloto sintético no tiene SMTP y se rellenan `MAIL_*` con valores
  inactivos, `MailHealthIndicator` pondrá `/actuator/health` en `DOWN` y el
  frontend no arrancará por `depends_on`. En ese caso, usar un override
  aislado con `MANAGEMENT_HEALTH_MAIL_ENABLED=false` y no llevarlo a
  producción.
- Construir fuera de la VM las dos imágenes Linux AMD64 y fijar sus digests.
  Límites medidos en el piloto: Java 512 MiB (pico ~376 MiB), Node 192 MiB
  (con 160 MiB el pico fue ~149 MiB y quedaba poco margen) y Caddy 96 MiB
  (alcanzó el tope de 64 MiB). Añadir 1 GiB de swap como resguardo. Medir
  memoria, espacio, reinicios y créditos de CPU; ajustar con evidencia.

Validación sin crear servicios desde el repositorio:

```sh
python3 -B -m unittest discover -s scripts -p test_managed_mysql.py
docker compose -p gtm-pilot --env-file /etc/gtm/gtm.env -f docker-compose.managed.yml config -q
```

Solo tras autorizar el despliegue y verificar la recuperación:

```sh
docker compose -p gtm-pilot --env-file /etc/gtm/gtm.env -f docker-compose.managed.yml up -d --wait
```

Probar registro, cookies, CSRF, recuperación por correo, carga y descarga
de adjuntos y avisos. Verificar que `/actuator` y la documentación interna
no se sirven desde el exterior. Suspender el piloto si hay reinicios por
memoria o los costes exceden el presupuesto previsto.

## Evidencia del piloto (2026-12-22 UTC)

- Azure for Students, México Central, grupo `rg-gtm-pilot-48h` exclusivo y
  eliminación programada para el 2026-12-24 a las 01:21:25 UTC.
- VM Linux x64 `Standard_B2ats_v2`, disco P6 de 64 GiB e IPv4 Standard con
  DNS de Azure; solo 80/443 públicos y 22 restringido a la IP del operador.
- MySQL Flexible Server 8.4 B1ms de 20 GiB en subred delegada, con zona DNS
  privada enlazada a la VNet. El FQDN oficial resolvió dentro de la VNet a
  una IP privada y la API conectó con `sslMode=VERIFY_IDENTITY`.
- Caddy 2.11.9 en contenedor obtuvo un certificado Let's Encrypt por HTTP-01
  para el FQDN de Azure. `/api/v2/*` se dirigió a la API y el resto al
  frontend; `/actuator`, `/swagger` y `/v3/api-docs` no fueron públicos y
  HTTP redirigió con 308 a HTTPS.
- Flujo sintético comprobado en Azure: registro con Turnstile de prueba,
  login, cookies `Secure`/`HttpOnly`/`SameSite=Lax`, CSRF, alta y listado de
  tareas, carga y descarga de adjunto con hash coincidente, rotación de
  refresh, logout y 401 posterior. La recuperación respondió 200 genérico
  sin SMTP; el fallo de envío quedó como advertencia sin datos personales.
- Sin reinicios ni OOM durante las verificaciones. En reposo el uso de CPU
  fue casi nulo; 15/15 respuestas 200 en comprobaciones externas de `/` y
  `/api/health` (0,55 s y 0,30 s de media). No es una prueba de carga.
- Límites observados: API 512 MiB (pico 376 MiB), Node 192 MiB (pico 149 MiB
  con 160 MiB) y Caddy 96 MiB (evento de tope con 64 MiB). 836 MiB de RAM
  visibles y 1 GiB de swap.
- Al cierre de estas comprobaciones el portal aún mostraba 100/100 USD de
  crédito y 0,00 USD de coste de diciembre; la API de Costes devolvía 0,0.
  Confirmar cuando Azure publique los cargos y no asumir las bonificaciones
  antes de eso.

## Datos y reversión

El volumen `gtm-pilot_uploads` reside en el disco de la VM. Respaldarlo
cifrado fuera de la VM junto con una copia consistente de MySQL. Suspender
escrituras al crear el par. Ensayar la restauración en un destino aislado
antes de aceptar datos reales. Adaptar el [procedimiento](backup-restore.md)
usando el cliente MySQL con TLS y un archivo de opciones protegido en lugar
de `docker compose exec mysql`. Aplicar el máximo de 30 días del ADR-0012
a todas las copias. Para revertir, volver a los digests compatibles previos
y mantener el proyecto y el volumen. Detener contenedores no detiene la
facturación de Azure. La desasignación de la VM puede seguir dejando cargos
por disco, IP, base administrada y respaldos.
