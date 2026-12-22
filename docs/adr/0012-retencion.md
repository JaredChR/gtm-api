# ADR-0012 - Retención de datos y limpieza de credenciales

Aceptado · 2026-12-21 · #81 · Complementa [ADR-0011](0011-sesiones-web.md).

## Contexto

Caducar una credencial impide su uso, pero su fila permanece en MySQL.
La limpieza de OAuth dependía de que alguien iniciara otra autorización.
Queremos evitar la acumulación sin perder la detección de reutilización.

## Decisión

Cada día a las **03:30 UTC**, una transacción elimina las filas que hayan
superado los siguientes plazos. La hora de ejecución puede añadir hasta un día
de espera si el servicio está disponible. Si está detenido, la siguiente
ejecución incluye los registros pendientes.

| Datos | Plazo |
|---|---|
| Refresh de ambas versiones, incluso revocados | 24 horas después de caducar. La revocación sola nunca basta. |
| Recuperación de contraseña (validez predeterminada: 30 min) | 24 horas desde el uso, invalidación o caducidad, lo que ocurra primero. |
| Estado OAuth y verificador PKCE (validez predeterminada: 10 min) | 24 horas después de caducar. |
| Cuentas inactivas | Se conservan hasta que el titular solicite el borrado. |
| Tareas, adjuntos y recordatorios | Hasta que el titular los elimine, elimine la tarea que los contiene o cierre la cuenta. |
| Copias de MySQL y adjuntos | Máximo 30 días desde su creación; responsabilidad del operador. |

La baja elimina los datos activos de la cuenta sin periodo de gracia. El
borrado de archivos se intenta durante la operación; si falla, el operador
debe investigar el aviso y reconciliar los archivos con la base. MySQL y el
sistema de archivos no comparten transacción. La limpieza programada únicamente
actúa sobre las tres tablas de credenciales.

## Activación y consecuencias

Plan aprobado para instalaciones existentes: antes de actualizar, realizar un
[respaldo y prueba de restauración](../operations/backup-restore.md), detener
escritores antiguos y comprobar estos recuentos sobre una copia aislada:

```sql
SET @limite = UTC_TIMESTAMP() - INTERVAL 1 DAY;
SELECT COUNT(*) FROM refresh_tokens WHERE expires_at < @limite;
SELECT COUNT(*) FROM password_reset_tokens WHERE expires_at < @limite OR used_at < @limite;
SELECT COUNT(*) FROM oauth_authorization_states WHERE expires_at < @limite;
```

El primer ciclo incluye filas históricas que cumplen el criterio. No hay
borrado durante la migración. Para aplazar o suspender la tarea, configurar
`APP_RETENTION_CRON=-` y reiniciar el servicio. Con el volumen de la demo
basta una transacción diaria; revisar la duración y los bloqueos antes de un
despliegue mayor. Un fallo revierte todo el ciclo. Tras un ciclo confirmado,
no restaurar credenciales caducadas para revertir el cambio.
