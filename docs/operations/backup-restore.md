# Backup y restauración — GTM

Fecha: 2026-12-14. Estado: procedimiento verificable con prueba aislada
automatizada (`scripts/verify-backup-restore.ps1`).

## Alcance

Un respaldo completo de GTM requiere:

1. Base de datos MySQL (`db_data`).
2. Directorio privado de adjuntos (`uploads`).

Los respaldos contienen datos personales y archivos privados: no deben
versionarse, publicarse ni copiarse a servicios externos sin autorización. Se
recomienda cifrarlos en reposo y restringir su acceso.

## Prueba aislada automatizada

```powershell
pwsh -File scripts/verify-backup-restore.ps1
```

El script:

- Crea dos contenedores MySQL efímeros propios (nombres aleatorios, sin montar
  ni tocar los volúmenes existentes del proyecto).
- Aplica las migraciones `V1..V10` en el origen e inserta una tarea y etiqueta
  sintéticas.
- Genera un archivo binario sintético, lo archiva con `tar`, lo restaura y
  compara su SHA-256.
- Ejecuta `mysqldump --single-transaction --routines --triggers --databases gtm`
  y restaura el volcado en un contenedor limpio.
- Compara `CHECKSUM TABLE` de las tablas principales antes/después y verifica
  que la fila sintética existe.
- Elimina únicamente sus contenedores y archivos temporales al finalizar.

Evidencia esperada: salida `OK DB-005 smoke de backup/restauración aislado`,
número de tablas restauradas, SHA-256 del volcado y checksums coincidentes.

## Backup de la demo local (Compose)

Ejecutar desde `gtm-api` sin imprimir secretos. El nombre del proyecto/volumen
puede consultarse con `docker volume ls`; ajustar según el proyecto activo. No
borrar ni sobrescribir volúmenes existentes sin autorización.

```powershell
# Base de datos (usa las variables del contenedor; no las muestra en consola)
docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysqldump -u"$MYSQL_USER" --single-transaction --routines --triggers --databases "$MYSQL_DATABASE"' > gtm-db-backup.sql

# Adjuntos (sustituir <proyecto>_uploads por el volumen real)
docker run --rm -v <proyecto>_uploads:/data:ro -v ${PWD}:/backup alpine tar czf /backup/gtm-uploads.tgz -C /data .

Get-FileHash -Algorithm SHA256 gtm-db-backup.sql, gtm-uploads.tgz
```

Guardar los artefactos cifrados fuera del repositorio con acceso restringido.
El operador debe configurar una caducidad máxima de **30 días** desde la
creación para cada copia de MySQL y adjuntos, incluidas réplicas y versiones,
y verificar que no queden copias vencidas. La aplicación carece de acceso a
estos respaldos. Antes de reabrir una restauración, reaplicar las bajas y
borrados posteriores al respaldo e invalidar las credenciales restauradas.
Ver [ADR-0012](../adr/0012-retencion.md) para la limpieza de MySQL.

## Copia diaria automática

`scripts/backup/gtm-backup.sh` se ejecuta a las 08:00 UTC con un temporizador de
systemd. Cifra MySQL y los adjuntos con el certificado público, y los sube a
Azure Blob Storage en `gtm-backups/daily/<fecha>/`. `manifest.txt` se sube al
final con la versión de Flyway y los SHA-256 del contenido sin cifrar: una
carpeta sin manifiesto es una copia incompleta.

- La VM se autentica con su identidad administrada, sin claves guardadas. El rol
  «GTM Backup Writer» solo crea blobs: no puede leerlos, sobrescribirlos ni
  borrarlos. Cualquier contenedor de la VM puede obtener ese mismo permiso.
- Una regla del ciclo de vida borra cada copia tras 27 días. Azure puede tardar
  uno o dos más, dentro de los 30 de [ADR-0012](../adr/0012-retencion.md).
- Si falla, `gtm-backup-alert.service` envía un correo por el SMTP de la API. No
  avisa si la VM está apagada o el SMTP no responde: comprobar cada mes que hay
  copias recientes y restaurar una.
- No incluye `/etc/gtm/gtm.env` ni protege de la pérdida de la suscripción o de
  la región: conservar además la copia manual fuera de Azure.

Instalación:

1. Activar la identidad asignada por el sistema en la VM y copiar su Object ID.
2. Desplegar `scripts/backup/azure-backup-storage.json` en el grupo de recursos
   con ese `vmPrincipalId`. Requiere permisos para crear roles.
3. En la VM, copiar el certificado a `/etc/gtm/gtm-backup-cert.pem` y crear
   `/etc/gtm/backup.env` (modo 600) con `BACKUP_ACCOUNT`, `BACKUP_CONTAINER` y
   `BACKUP_ALERT_TO`.
4. Instalar el script y las unidades, y probar la copia y el aviso:

   ```sh
   install -m 755 gtm-backup.sh /usr/local/sbin/gtm-backup
   install -m 644 gtm-backup.service gtm-backup-alert.service gtm-backup.timer /etc/systemd/system/
   systemctl daemon-reload && systemctl enable --now gtm-backup.timer
   systemctl start gtm-backup.service && journalctl -u gtm-backup -n 5
   systemctl start gtm-backup-alert.service
   ```

Para leer las copias, asignarse «Storage Blob Data Reader» en el contenedor,
descargar la carpeta y descifrarla como en la copia externa (paso 5).

## Copia externa de producción

Los respaldos previos a cada despliegue viven en el disco de la VM: no protegen
de su pérdida. La copia externa se hace a mano y se cifra en la VM, de modo que
ningún dato sale ni se guarda allí en claro.

1. En el equipo del operador, crear una sola vez el par de claves. La privada
   no se copia a la VM; guardar otra copia en un gestor de contraseñas, porque
   sin ella los respaldos no se pueden abrir.

   ```sh
   openssl req -x509 -newkey rsa:3072 -nodes -keyout gtm-backup-key.pem \
     -out gtm-backup-cert.pem -days 3650 -subj '/CN=gtm-backup'
   ```

2. Abrir el puerto 22 solo para la IP del operador y copiar el certificado.
3. En la VM, con un archivo de opciones protegido (`umask 077`) y
   `ssl-mode=VERIFY_IDENTITY`:

   ```sh
   cifrar() { openssl cms -encrypt -binary -stream -aes-256-cbc -outform DER -out "$1" gtm-backup-cert.pem; }
   mysqldump --defaults-extra-file="$OPCIONES" --single-transaction --routines \
     --triggers --no-tablespaces --set-gtid-purged=OFF "$DB_NAME" | cifrar gtm.sql.cms
   tar -C "$VOLUMEN_UPLOADS" -czf - . | cifrar uploads.tgz.cms
   ```

   Usar `set -o pipefail` y guardar el SHA-256 de cada flujo antes de cifrar y
   el `CHECKSUM TABLE` de las tablas.
4. Descargar los archivos, borrar los de la VM y cerrar el puerto 22.
5. Descifrar con `openssl cms -decrypt -binary -inform DER -inkey
   gtm-backup-key.pem`. En un MySQL 8.4 sin red, crear la base (el volcado no
   incluye `CREATE DATABASE`), importar con `mysql gtm < gtm.sql` y comparar hashes y
   `CHECKSUM TABLE`. Borrar después los archivos en claro.

La configuración con secretos (`/etc/gtm/gtm.env`) no forma parte de la copia:
guardarla aparte en un gestor de contraseñas. Se aplica la caducidad de 30 días.

Ensayos:

- 2026-12-26 y 2026-12-27 UTC, copias de producción: 14 tablas en V12 con
  checksums idénticos. No había adjuntos en producción.
- 2026-12-27 UTC, datos sintéticos: un adjunto subido por la API v2 se cifró,
  se restauró en otra base y otro contenedor y su propietario lo descargó
  idéntico; se denegó el acceso anónimo y el de otra cuenta.

Pendiente: recuperación completa en una VM nueva, incluida `gtm.env`.

## Restauración aislada y verificación

No restaurar directamente sobre una base en uso. Levantar un MySQL aislado con
el mismo motor (`mysql:8.4.13`) y aplicar el volcado:

```powershell
docker run -d --name gtm-restore-mysql -e MYSQL_ROOT_PASSWORD=<temporal> -e MYSQL_DATABASE=gtm mysql:8.4.13
docker cp gtm-db-backup.sql gtm-restore-mysql:/tmp/gtm-db-backup.sql
docker exec gtm-restore-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot < /tmp/gtm-db-backup.sql'
docker exec gtm-restore-mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B -e "CHECKSUM TABLE gtm.usuarios, gtm.tareas, gtm.etiquetas, gtm.recordatorios, gtm.identidades_oauth, gtm.oauth_authorization_states"'
```

Para adjuntos, extraer `gtm-uploads.tgz` en un directorio aislado y comparar
SHA-256 de una muestra antes de promoverlo. El `UPLOAD_DIR` del contenedor de la
API debe apuntar al volumen restaurado solo tras validar integridad y permisos.
Conservar la misma ruta interna (`/app/uploads`): `adjuntos.path` guarda rutas
absolutas y la API responde 404 si el archivo queda fuera de `UPLOAD_DIR`. Los
archivos deben ser legibles y modificables por el usuario `spring`.

## Rollback

- Mantener el respaldo previo al cambio hasta completar la verificación.
- Si la restauración falla, descartar el contenedor/base aislados, no borrar el
  respaldo y repetir en un entorno limpio.
- En un despliegue real, restaurar primero en entorno aislado; promover solo con
  autorización y ventana de mantenimiento.
