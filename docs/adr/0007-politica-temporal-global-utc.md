# ADR-0007 — Política temporal global en UTC

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

GTM mezclaba `LocalDateTime` naive con zonas del servidor, de la JVM y del
navegador. Algunas rutas usaban `LocalDateTime.now()` (zona del servidor),
otras `ZoneOffset.UTC`, los timestamps JPA dependían de la zona de la JVM y el
frontend enviaba fechas `datetime-local` sin offset. Esto provocaba
vencimientos, calendario, recordatorios y sesiones incorrectos al cambiar de
zona horaria.

## Decisión

- **Instante único:** todo instante persistido, calculado o transportado por la
  API es UTC. La zona horaria IANA del usuario (`zonaHoraria`) es solo una
  preferencia de presentación/entrada del cliente.
- **API JSON:** los campos de fecha/hora se serializan como ISO-8601 UTC con
  sufijo `Z` (`fechaVencimiento`, `createdAt`, `updatedAt`, `programadoPara`,
  `notificadoEn`, `leidoEn`, `creadaEn`, `expiraEn`, `checkedAt`, etc.).
  La entrada acepta `Z`, un offset explícito (se convierte al mismo instante
  UTC) o un valor naive legado que se interpreta como UTC.
- **Query params:** `desde` y `hasta` aceptan ISO-8601 con `Z` u offset y se
  normalizan a UTC antes de consultar.
- **Backend:** se centraliza el reloj en `TiempoUtc.ahora()` (siempre
  `ZoneOffset.UTC`), se configuran `hibernate.jdbc.time_zone=UTC` y
  `spring.jackson.time-zone=UTC`, y los timestamps de entidades se asignan con
  `@PrePersist`/`@PreUpdate` en UTC en lugar de depender de la zona de la JVM.
- **Base de datos:** columnas `DATETIME`/`TIMESTAMP` interpretadas como UTC;
  la conexión MySQL usa `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`.
  La migración `V10__temporal_policy_utc.sql` documenta la política en el
  esquema sin reescribir valores históricos ambiguos.
- **Frontend:** los inputs `datetime-local` se convierten de hora local del
  navegador a UTC ISO (`Z`) al enviar y de UTC a hora local al mostrar; el
  calendario calcula los límites del día local y los envía como instantes UTC;
  las tareas se agrupan por día local.
- **Datos históricos:** las fechas de vencimiento creadas antes de esta política
  podrían haberse introducido como hora local sin offset. No se convierten
  automáticamente porque no es posible inferir la zona del navegador de origen;
  deben revisarse o recrearse en datos de demo.

## Consecuencias

- Las consultas de próximos vencimientos, calendario y recordaciones son
  independientes de la zona por defecto del servidor o de la JVM.
- Los clientes v1 que enviaban fechas naive siguen funcionando (se asumen UTC);
  los clientes nuevos deben enviar `Z` u offset explícito.
- Las pruebas cubren conversión de offsets (Costa Rica, Tokio, DST de Nueva
  York), serialización con `Z`, calendario entre zonas y timestamps JPA con la
  JVM en otra zona horaria.
