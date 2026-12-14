# Incidente de exposición histórica de credenciales OAuth — 2026-12-14

Estado: **contención local completada; verificación y revocación externa pendiente del propietario**.

## Resumen sanitizado

El artefacto público `gtm-backend-1.1.0.jar` asociado a la release `v1.1.0`
contenía dos valores literales con formato de secreto OAuth de Google y GitHub
en `BOOT-INF/classes/application.properties`. El digest del archivo se comprobó
contra el publicado en GitHub. No se reproducen valores en este documento ni en
el repositorio.

Los valores no coincidían con los secretos actuales del archivo `.env` local,
lo que no demuestra que hayan sido revocados. No se verificó vigencia ni se
observó abuso en proveedores. `v1.1.1` referencia variables de entorno.

## Acciones realizadas en el repositorio

- La configuración versionada (`src/main/resources/application.properties` y
  `src/test/resources/application.properties`) ya no contiene secretos ni
  valores privados por defecto.
- La configuración privada local se conserva fuera de Git en
  `config/application-local.properties` (ignorada) y `.env` (ignorado).
- `.dockerignore` excluye `.env`, propiedades locales, claves y certificados.
- Las credenciales requeridas se inyectan por entorno; OAuth y Turnstile se
  transmiten explícitamente desde Compose.
- Este incidente se referencia como `GTM-SEC-001` en el plan maestro.

## Acciones pendientes que requieren al propietario

1. Revocar o rotar en Google Cloud y GitHub las credenciales históricas del
   release `v1.1.0` (aunque parezcan antiguas).
2. Revisar registros de actividad OAuth de ambos proveedores por accesos no
   reconocidos.
3. Revisar releases, cachés, forks, canales de publicación y copias externas
   del JAR afectado. No redistribuir el binario.
4. Autorizar la retirada o marcado del artefacto histórico cuando se haya
   verificado el alcance.
5. Confirmar que los secretos activos actuales son nuevos y rotar cualquier
   valor que haya podido compartirse fuera de `.env`.
6. Documentar la fecha de revocación y el resultado de la revisión sin incluir
   valores de secretos.

Hasta completar los pasos 1–5 no debe declararse cerrado `GTM-SEC-001` ni
publicarse un nuevo artefacto sin inspección previa (`V7`).

## Verificación del repositorio

- Escaneo de los archivos modificados y del JAR empaquetado sin coincidencias
  con patrones de secretos.
- `git check-ignore` confirma `.env`, `config/application-local.properties` y
  credenciales locales ignoradas.
- No se han encontrado credenciales activas en el historial reciente; falta un
  escaneo especializado completo del historial y de artefactos distribuidos.
