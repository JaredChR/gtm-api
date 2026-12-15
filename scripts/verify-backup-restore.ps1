param(
    [string]$MysqlImage = "mysql:8.4.13@sha256:32e5836cf9530d670b55a27114f647c7d6bca27efacb87b47f83b41e7362c378"
)

# Verificación aislada de backup/restauración (GTM-DB-005).
# Crea dos contenedores efímeros propios con nombres aleatorios, aplica las
# migraciones V1..V10, inserta datos sintéticos, respalda, restaura en un
# contenedor limpio y compara checksums. No monta ni elimina volúmenes
# existentes del proyecto.

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$migrationsDir = Join-Path $root "src/main/resources/db/migration"
if (-not (Test-Path $migrationsDir)) {
    throw "No se encontró el directorio de migraciones: $migrationsDir"
}

$tag = [Guid]::NewGuid().ToString("N").Substring(0, 8)
$sourceName = "gtm-backup-src-$tag"
$targetName = "gtm-backup-dst-$tag"
$tempRoot = Join-Path $env:TEMP "gtm-backup-smoke-$tag"
$rootPassword = "smoke-root-$tag"
$checksumTables = "gtm.usuarios, gtm.tareas, gtm.etiquetas, gtm.refresh_tokens, gtm.password_reset_tokens, gtm.recordatorios, gtm.identidades_oauth, gtm.oauth_authorization_states"

function Wait-MySql {
    param([string]$ContainerName)
    for ($i = 0; $i -lt 90; $i++) {
        docker exec $ContainerName sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqladmin ping -h 127.0.0.1 -uroot --silent' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) {
            return
        }
        Start-Sleep -Seconds 1
    }
    throw "MySQL no estuvo listo en el contenedor $ContainerName"
}

function Run-SqlFile {
    param([string]$ContainerName, [string]$LocalFile, [string]$TargetFile)
    docker cp $LocalFile "${ContainerName}:${TargetFile}"
    if ($LASTEXITCODE -ne 0) { throw "No se pudo copiar $LocalFile" }
    docker exec $ContainerName sh -c "MYSQL_PWD=`"`$MYSQL_ROOT_PASSWORD`" mysql -uroot gtm < $TargetFile"
    if ($LASTEXITCODE -ne 0) { throw "Falló la ejecución de $TargetFile" }
}

function Get-TableChecksums {
    param([string]$ContainerName)
    $output = docker exec $ContainerName sh -c "MYSQL_PWD=`"`$MYSQL_ROOT_PASSWORD`" mysql -uroot -N -B -e 'CHECKSUM TABLE $checksumTables'"
    if ($LASTEXITCODE -ne 0) { throw "No se pudieron calcular checksums en $ContainerName" }
    return ($output | ForEach-Object { $_.Trim() } | Where-Object { $_ -ne "" })
}

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    throw "Docker es requerido para la verificación aislada de backup/restauración."
}

New-Item -ItemType Directory -Force -Path $tempRoot | Out-Null
try {
    docker run -d --name $sourceName --label gtm.backup-smoke=true `
        -e "MYSQL_ROOT_PASSWORD=$rootPassword" -e "MYSQL_DATABASE=gtm" $MysqlImage | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "No se pudo iniciar el contenedor MySQL origen." }
    Wait-MySql -ContainerName $sourceName

    # Aplicar en orden numérico de versión (V1, V2, ..., V10), no lexicográfico.
    $migrationFiles = Get-ChildItem -Path $migrationsDir -Filter "V*.sql" |
        Sort-Object { [int]([regex]::Match($_.Name, '^V(\d+)__').Groups[1].Value) }
    if (-not $migrationFiles) { throw "No se encontraron migraciones en $migrationsDir" }
    foreach ($migration in $migrationFiles) {
        Run-SqlFile -ContainerName $sourceName -LocalFile $migration.FullName -TargetFile "/tmp/$($migration.Name)"
    }

    $sampleSql = Join-Path $tempRoot "sample.sql"
    @"
INSERT INTO gtm.tareas (usuario_id, titulo, descripcion, prioridad, estado)
SELECT id, 'Tarea backup smoke', 'Dato sintetico', 'ALTA', 'PENDIENTE'
FROM gtm.usuarios ORDER BY id LIMIT 1;
INSERT INTO gtm.etiquetas (usuario_id, nombre, color_hex)
SELECT id, 'etiqueta-backup', '#24547A'
FROM gtm.usuarios ORDER BY id LIMIT 1;
"@ | Set-Content -Path $sampleSql -Encoding utf8
    Run-SqlFile -ContainerName $sourceName -LocalFile $sampleSql -TargetFile "/tmp/sample.sql"

    # Archivo binario sintético para comprobar también el respaldo de adjuntos.
    $uploadsSrc = Join-Path $tempRoot "uploads-src"
    $uploadsDst = Join-Path $tempRoot "uploads-restore"
    New-Item -ItemType Directory -Force -Path $uploadsSrc | Out-Null
    $bytes = New-Object byte[] 2048
    [System.Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
    $sampleFile = Join-Path $uploadsSrc "evidencia.bin"
    [System.IO.File]::WriteAllBytes($sampleFile, $bytes)
    $uploadsArchive = Join-Path $tempRoot "uploads.tgz"
    tar -czf $uploadsArchive -C $uploadsSrc .
    if ($LASTEXITCODE -ne 0) { throw "No se pudo archivar uploads sintéticos." }
    New-Item -ItemType Directory -Force -Path $uploadsDst | Out-Null
    tar -xzf $uploadsArchive -C $uploadsDst
    if ($LASTEXITCODE -ne 0) { throw "No se pudo restaurar el archivo de uploads." }
    $hashOrigen = (Get-FileHash -Algorithm SHA256 $sampleFile).Hash
    $hashRestaurado = (Get-FileHash -Algorithm SHA256 (Join-Path $uploadsDst "evidencia.bin")).Hash
    if ($hashOrigen -ne $hashRestaurado) { throw "La integridad del archivo de uploads no coincide." }

    docker exec $sourceName sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --routines --triggers --databases gtm > /tmp/gtm-backup.sql'
    if ($LASTEXITCODE -ne 0) { throw "Falló mysqldump en el contenedor origen." }
    $backupFile = Join-Path $tempRoot "gtm-backup.sql"
    docker cp "${sourceName}:/tmp/gtm-backup.sql" $backupFile
    if ($LASTEXITCODE -ne 0) { throw "No se pudo extraer el respaldo SQL." }
    $backupHash = (Get-FileHash -Algorithm SHA256 $backupFile).Hash

    $checksumsBefore = Get-TableChecksums -ContainerName $sourceName

    docker run -d --name $targetName --label gtm.backup-smoke=true `
        -e "MYSQL_ROOT_PASSWORD=$rootPassword" -e "MYSQL_DATABASE=gtm" $MysqlImage | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "No se pudo iniciar el contenedor MySQL destino." }
    Wait-MySql -ContainerName $targetName

    docker cp $backupFile "${targetName}:/tmp/gtm-backup.sql"
    if ($LASTEXITCODE -ne 0) { throw "No se pudo copiar el respaldo al destino." }
    docker exec $targetName sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot < /tmp/gtm-backup.sql'
    if ($LASTEXITCODE -ne 0) { throw "Falló la restauración del respaldo SQL." }

    $checksumsAfter = Get-TableChecksums -ContainerName $targetName
    if (($checksumsBefore -join "`n") -ne ($checksumsAfter -join "`n")) {
        throw "Los checksums de tablas no coinciden tras restaurar.`nAntes:`n$($checksumsBefore -join "`n")`nDespués:`n$($checksumsAfter -join "`n")"
    }

    $tituloRestaurado = (docker exec $targetName sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B -e "SELECT titulo FROM gtm.tareas LIMIT 1"').Trim()
    if ($tituloRestaurado -ne "Tarea backup smoke") {
        throw "La fila sintética no se encontró tras la restauración."
    }
    $migraciones = (docker exec $targetName sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = ''gtm''"').Trim()

    Write-Output "OK DB-005 smoke de backup/restauración aislado"
    Write-Output "Tablas restauradas: $migraciones"
    Write-Output "Backup SQL SHA-256: $backupHash"
    Write-Output "Checksums coincidentes:"
    $checksumsAfter | ForEach-Object { Write-Output "  $_" }
    Write-Output "Archivo uploads restaurado con SHA-256 coincidente: $hashRestaurado"
}
finally {
    docker rm -f $sourceName $targetName 2>$null | Out-Null
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $tempRoot
}
