# ADR-0004 — Recordatorios internos con programación UTC

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

El plan excluye recordatorios por correo y requiere avisos internos únicos para
tareas abiertas, sin alertar tareas cerradas. Las fechas naive existentes
requieren una semántica explícita para nuevas funciones.

## Decisión

- Persistir `recordatorios` con `programado_para`, `notificado_en` y
  `leido_en` en UTC (ISO-8601 sin offset en el DTO v2, interpretado como UTC).
- Exigir fecha futura al crear y permitir solo tareas propias abiertas.
- Procesar periódicamente (`app.reminders.poll-interval-ms`) los pendientes
  vencidos: pasar a `NOTIFICADO` una sola vez, o a `CANCELADO` si la tarea está
  completada/cancelada.
- Marcar `LEIDO` solo desde `NOTIFICADO`; borrar recordatorios al eliminar la
  tarea o la cuenta.
- Convertir en el frontend entre `datetime-local` local y UTC.

## Consecuencias

- El procesador es idempotente por estado y adecuado para una instancia local;
  en despliegue multiinstancia convendría coordinación o bloqueo.
- La política temporal general del resto de columnas sigue pendiente de
  `GTM-DB-004`.
