#!/usr/bin/env bash
# Copia diaria cifrada de MySQL y adjuntos a Azure Blob Storage (GTM-DB-005).
# Uso: gtm-backup.sh run | alert
# La VM solo tiene el certificado público: puede cifrar, no abrir las copias.
# Ver docs/operations/backup-restore.md.
set -euo pipefail
umask 077

: "${BACKUP_ACCOUNT:?}" "${BACKUP_CONTAINER:?}"
CERT=${BACKUP_CERT:-/etc/gtm/gtm-backup-cert.pem}
API=${BACKUP_API_CONTAINER:-gtm-api-1}
UPLOADS=${BACKUP_UPLOADS_DIR:-/var/lib/docker/volumes/gtm_uploads/_data}
CA=/etc/ssl/certs/ca-certificates.crt

# Credenciales en tmpfs; las copias, ya cifradas, en disco.
secrets=$(mktemp -d "${RUNTIME_DIRECTORY:-/run}/gtm-backup.XXXXXXXX")
work=$(mktemp -d /var/tmp/gtm-backup.XXXXXXXX)
trap 'rm -rf -- "$secrets" "$work"' EXIT

# Lee la configuración de la API en marcha para no duplicar secretos.
# Escribe archivos de opciones: nada sensible llega a los argumentos.
load_config() {
    docker inspect "$API" | python3 -I -c '
import json, re, sys
mode, out, ca, to = sys.argv[1:]
env = dict(v.split("=", 1) for v in json.load(sys.stdin)[0]["Config"]["Env"])
def quoted(value):
    if "\n" in value or "\r" in value:
        sys.exit("Valor de configuración no admitido")
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
with open(out, "w", encoding="utf-8") as f:
    if mode == "mysql":
        url = re.match(r"jdbc:mysql://([A-Za-z0-9.-]+):(\d+)/(\w+)(?:\?|$)", env["DB_URL"])
        if not url:
            sys.exit("DB_URL no reconocida")
        print("[client]\nssl-mode=VERIFY_IDENTITY\nssl-ca=" + ca, file=f)
        print("host=" + url[1] + "\nport=" + url[2], file=f)
        print("user=" + quoted(env["DB_USERNAME"]), file=f)
        print("password=" + quoted(env["DB_PASSWORD"]), file=f)
        print(url[3])
    else:
        print("url = " + quoted("smtp://" + env["MAIL_HOST"] + ":" + env["MAIL_PORT"]), file=f)
        print("user = " + quoted(env["MAIL_USERNAME"] + ":" + env["MAIL_PASSWORD"]), file=f)
        print("mail-from = " + quoted(env["MAIL_FROM"]), file=f)
        print("mail-rcpt = " + quoted(to), file=f)
        print(env["MAIL_FROM"])
' "$1" "$2" "$CA" "${BACKUP_ALERT_TO:-}"
}

# Cifra la entrada estándar y guarda el SHA-256 del contenido en claro.
encrypt() {
    local name=$1 pid
    mkfifo "$work/hash"
    sha256sum < "$work/hash" > "$work/$name.sha256" &
    pid=$!
    tee "$work/hash" | openssl cms -encrypt -binary -stream -aes-256-cbc \
        -outform DER -out "$work/$name.cms" "$CERT"
    wait "$pid"
    rm -- "$work/hash"
}

# GNU tar sale con 1 si un archivo cambia mientras lo lee (subidas en curso).
archive_uploads() {
    local rc=0
    tar -C "$UPLOADS" --warning=no-file-changed -czf - . || rc=$?
    [ "$rc" -le 1 ]
}

upload() {
    local file=$1 blob=$2 md5
    md5=$(openssl md5 -binary "$file" | base64)
    curl -fsS --retry 4 --retry-delay 5 --connect-timeout 15 --max-time 1200 \
        -K "$secrets/azure" -T "$file" \
        -H 'x-ms-version: 2023-11-03' -H 'x-ms-blob-type: BlockBlob' \
        -H 'If-None-Match: *' -H "Content-MD5: $md5" -H 'Expect:' \
        "https://$BACKUP_ACCOUNT.blob.core.windows.net/$BACKUP_CONTAINER/$blob"
}

run() {
    local db stamp version file
    openssl x509 -in "$CERT" -noout -checkend 2592000 > /dev/null
    [ -d "$UPLOADS" ]
    stamp=$(date -u +%Y%m%dT%H%M%SZ)
    db=$(load_config mysql "$secrets/mysql")
    version=$(mysql --defaults-extra-file="$secrets/mysql" -NB "$db" -e \
        'SELECT version FROM flyway_schema_history WHERE success=1 ORDER BY installed_rank DESC LIMIT 1')
    [ -n "$version" ]

    # Primero la base: un archivo subido después solo sobra, no falta.
    mysqldump --defaults-extra-file="$secrets/mysql" --single-transaction --routines \
        --triggers --no-tablespaces --set-gtid-purged=OFF "$db" | encrypt gtm.sql
    archive_uploads | encrypt uploads.tgz

    curl -fsS --retry 4 --max-time 20 -H 'Metadata: true' --noproxy '*' \
        'http://169.254.169.254/metadata/identity/oauth2/token?api-version=2018-02-01&resource=https%3A%2F%2Fstorage.azure.com%2F' \
        | python3 -I -c 'import json,sys; print("header = \"Authorization: Bearer " + json.load(sys.stdin)["access_token"] + "\"")' \
        > "$secrets/azure"

    # El manifiesto va al final: sin él, la copia está incompleta.
    {
        echo "created=$stamp"
        echo "flyway=$version"
        for file in gtm.sql uploads.tgz; do
            echo "$file sha256=$(cut -d' ' -f1 "$work/$file.sha256")"
        done
    } > "$work/manifest.txt"
    for file in gtm.sql.cms uploads.tgz.cms manifest.txt; do
        upload "$work/$file" "daily/$stamp/$file"
    done
    echo "Copia $stamp completa: Flyway V$version, $(stat -c %s "$work/gtm.sql.cms") + $(stat -c %s "$work/uploads.tgz.cms") bytes"
}

alert() {
    local from
    : "${BACKUP_ALERT_TO:?}"
    from=$(load_config smtp "$secrets/smtp")
    {
        printf 'From: GTM <%s>\r\nTo: <%s>\r\n' "$from" "$BACKUP_ALERT_TO"
        printf 'Subject: GTM: backup failed\r\nDate: %s\r\n' "$(date -uR)"
        printf 'Content-Type: text/plain; charset=UTF-8\r\n\r\n'
        printf 'La copia diaria de GTM falló. En la VM: journalctl -u gtm-backup -n 50\r\n'
    } | curl -fsS --ssl-reqd --retry 3 --max-time 60 -K "$secrets/smtp" -T -
}

case "${1:-}" in
    run) run ;;
    alert) alert ;;
    *) echo "Uso: $0 run|alert" >&2; exit 2 ;;
esac
