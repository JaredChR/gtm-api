# GTM-INFRA-009: una VM con MySQL administrado

Referencia para una demostración académica. El ensayo local usa Linux en
Docker, credenciales sintéticas y MySQL separado. Falta verificar en Azure
la capacidad, el coste efectivo, TLS, SMTP, Turnstile y la restauración.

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
   restringir SSH a la IP del operador con autenticación por clave.
   Configurar MySQL en la misma región con TLS obligatorio y firewall que
   admita únicamente la IP de salida de la VM. Evitar la regla global de
   servicios Azure. No publicar MySQL en la VM.

## Configuración

- Crear una base `gtm` vacía en `utf8mb4`, con una cuenta limitada a esa
  base y permisos para las migraciones Flyway. Confirmar la compatibilidad
  de las migraciones y el acceso con `--ssl-mode=VERIFY_IDENTITY` desde la VM.
  Usar el FQDN oficial del servidor. No desactivar la verificación si falla.
- Copiar `compose.web-base.yml` y `docker-compose.managed.yml` al mismo
  directorio. Preparar `/etc/gtm/gtm.env` con permisos 600 a partir de
  `production.env.example`. Definir `GTM_MYSQL_HOST`, `DB_NAME`, `DB_USERNAME`
  y `DB_PASSWORD`; omitir `DB_ROOT_PASSWORD`. No copiar datos de la demo.
- Seguir el [runbook](production-runbook.md#3-https-proxy-inverso-y-mismo-origen)
  para Caddy, HTTPS, HSTS, cookies Secure y CSRF. Usar el mismo origen en
  el build de Next.js, CORS y la URL de recuperación. Configurar claves
  Turnstile reales para ese hostname y SMTP autenticado con STARTTLS.
- Construir fuera de la VM las dos imágenes Linux AMD64 y fijar sus digests.
  Los topes de memoria son 512 MiB para Java y 160 MiB para Node. Los 352 MiB
  restantes deben cubrir Ubuntu, Docker, Caddy y otros procesos. Medir
  memoria, espacio, reinicios y créditos de CPU durante el piloto.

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
