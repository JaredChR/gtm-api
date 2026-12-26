# ADR-0011 - Duración y revocación de sesiones web

Aceptado · 2026-12-21 · #81 · Complementa [ADR-0001](0001-sesion-web-v2-cookies-csrf.md).

## Contexto

Cada rotación concedía 30 días adicionales. Una sesión con actividad regular
podía durar indefinidamente. Además, dos solicitudes podían consumir el mismo
refresh y el rollback del 401 podía deshacer la revocación por reutilización.

## Decisión

- En v2, tanto con contraseña como con OAuth, el JWT dura como máximo 15 minutos.
  La sesión vence a los 14 días sin renovación o a los 30 días desde el login,
  lo que ocurra antes. `REFRESH_TOKEN_DAYS` puede acortar el límite absoluto.
  Una renovación correcta reinicia solo la inactividad. Así evitamos escribir en
  MySQL en cada lectura. El servidor limita también el JWT y ambas cookies al
  tiempo restante.
- Al iniciar sesión se conservan las nueve sesiones web más recientes de la
  cuenta y se añade la nueva. La antigüedad se mide desde el login en UTC.
  La emisión y la rotación se serializan por usuario. Cada refresh se usa una
  vez. Reutilizar uno ya rotado que aún no ha caducado cierra todas las sesiones
  de la cuenta, incluso cuando el servicio responde 401.
- Logout, revocación individual y desalojo por cupo **borran** el refresh
  (actualizado el 2026-12-26). Antes quedaban como revocados y, cuando el
  dispositivo cerrado intentaba renovar, parecía un robo y se cerraban todas las
  sesiones. Solo la rotación deja un refresh revocado. El cierre
  global, el cambio y la recuperación de contraseña borran todos. Los JWT
  emitidos siguen siendo autónomos hasta vencer. V1 conserva su vigencia previa.

## Consecuencias y transición

Dos pestañas que renueven a la vez pueden obligar a repetir el login. Se
prioriza la detección de reutilización frente a una ventana de tolerancia.
Los usuarios activos deben volver a identificarse al menos una vez al mes.

Antes de V11, [respaldar y ensayar la restauración](../operations/backup-restore.md).
Detener los escritores antiguos. V11 añade una columna nullable y toma como
inicio de cada sesión web vigente la emisión más antigua conocida para ese
token (`created_at`); el login original no se guardaba. Recorta el plazo a
14 días desde esa emisión sin extender vencimientos. El primer login aplica
el cupo a las cuentas que ya lo superaban. Los JWT anteriores conservan su
expiración. Para volver al binario anterior conservar la columna y los plazos
recortados; evitar reactivar credenciales restaurando datos antiguos.
