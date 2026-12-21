# ADR-0003 — Adjuntos privados con validación en servidor

- Estado: Aceptado
- Fecha: 2026-12-14

## Contexto

Los adjuntos se servían desde una ruta estática y confiaban en el MIME
declarado por el cliente, exponiendo archivos ajenos y tipos activos.

## Decisión

- Almacenar archivos fuera de recursos estáticos y descargarlos solo con
  autorización de propietario vía `/api/v2/adjuntos/{id}/descargar`.
- Validar tamaño (8 MB decimales), extensión, MIME permitido y firma binaria mínima
  (PDF, PNG, JPEG, WebP, ofimática OOXML/ODF, texto/CSV).
- No exponer rutas internas en DTO (`AdjuntoDto` sin `path`).
- Compensar archivos huérfanos si falla la transacción y borrar adjuntos al
  eliminar tarea o cuenta.
- Limitar la validación en cliente a UX; el backend siempre revalida.

## Consecuencias

- Revisión GTM-SEC-008: se reduce el límite inicial de 10 MB a 8 000 000
  bytes por archivo. Spring interpreta `8MB` como 8 MiB; ese límite para la
  solicitud deja 388 608 bytes para el formulario sin superar el umbral de
  SonarCloud S5693. El cambio solo se aplica a cargas nuevas.

- El frontend descarga mediante petición autenticada con cookies y no enlaza
  URLs públicas directas.
- El volumen `uploads` debe respaldarse junto con la base de datos.
