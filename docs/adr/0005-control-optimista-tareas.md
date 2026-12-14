# ADR-0005 — Control optimista en edición de tareas

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

Dos ediciones concurrentes de una tarea podían sobrescribirse silenciosamente,
perdiendo cambios del usuario.

## Decisión

- Añadir columna `version` (`V6__task_version.sql`) y `@Version` en `Tarea`.
- Exponer `version` en `TareaDto` como información de concurrencia.
- Traducir `ObjectOptimisticLockingFailureException`/`OptimisticLockException` a
  HTTP `409` con mensaje traducible y sin detalles internos.
- Probar el conflicto con dos transacciones reales en H2 y el manejador global.

## Consecuencias

- El cliente debe recargar antes de reintentar tras un `409`.
- No se requiere que el cliente envíe `version`: el servicio carga y guarda
  dentro de una transacción corta, por lo que el conflicto se detecta en el
  flush.
