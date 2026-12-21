# ADR-0009 — Códigos de error estables y versión explícita en tareas

- Estado: Aceptado
- Fecha: 2026-12-21
- Complementa: [ADR-0005](0005-control-optimista-tareas.md)

## Contexto

- El frontend traducía errores comparando el texto en español de `message`.
  Cualquier corrección de redacción rompía la traducción y el texto no es un
  contrato de integración (AGENTS.md §7).
- `GlobalExceptionHandler` importaba `java.nio.file.AccessDeniedException` y
  `javax.naming.AuthenticationException` en lugar de los tipos de Spring
  Security, por lo que una denegación de autorización dentro de la aplicación
  terminaba como `500`. Además, `NullPointerException` se respondía como `400`,
  culpando al cliente de un defecto del servidor.
- `@Version` solo detectaba transacciones simultáneas. Una pestaña con datos
  antiguos podía sobrescribir sin aviso una edición posterior, y la respuesta
  de PATCH devolvía la versión anterior al incremento porque el flush ocurría
  al confirmar la transacción.

## Decisión

- Añadir a `ApiResponse` el campo opcional `codigo` (omitido cuando es nulo).
  Los códigos están en `CodigoError` y se documentan en `docs/api/v2-contract.md`.
  Es un cambio aditivo: `success`, `message` y `errors` no cambian.
- Las excepciones de dominio pueden aportar un código específico mediante
  `ErrorConCodigo`; si no lo hacen, el manejador usa el código genérico del tipo.
  `ReglaNegocioException` (400) y `CredencialesInvalidasException` (401)
  extienden los tipos existentes para conservar su tratamiento.
- Usar `org.springframework.security.access.AccessDeniedException` (403
  `ACCESS_DENIED`) y `org.springframework.security.core.AuthenticationException`
  (401 `SESSION_INVALID`). `NullPointerException` cae en el manejador genérico
  (500 `INTERNAL_ERROR`).
- `ActualizarTareaRequest` acepta `version` opcional. Si no coincide con la
  versión vigente, el servicio lanza `ObjectOptimisticLockingFailureException`
  antes de modificar la entidad (409 `CONCURRENT_MODIFICATION`). El servicio usa
  `saveAndFlush` para que la respuesta contenga la versión incrementada.

## Consecuencias

- Los clientes deciden por `codigo` y recurren al estado HTTP para códigos
  desconocidos. Los códigos no se renombran ni se reutilizan.
- La API v1 también recibe `codigo`; los clientes que lo ignoren no se ven
  afectados.
- Enviar `version` es opcional para no romper clientes existentes. El frontend
  la envía desde el formulario de edición y no en acciones rápidas (por
  ejemplo, marcar como completada), donde la última escritura es aceptable.
- Los rechazos de la cadena de filtros de Spring Security (sesión ausente,
  CSRF, rol) usan el mismo sobre con `SESSION_INVALID`, `CSRF_INVALID` o
  `ACCESS_DENIED` (`SecurityErrorResponses`). Delegan primero en los
  manejadores Bearer estándar, por lo que v1 conserva `WWW-Authenticate`.
- La propiedad entre tareas y etiquetas se sigue imponiendo en el servicio
  (`resolverEtiquetasDelUsuario`), cubierta por pruebas de regresión.
