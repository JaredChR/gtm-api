# Incidente de exposición histórica de credenciales OAuth — 2026-12-14

Estado: **cerrado el 2026-12-20** (artefacto retirado, credenciales rotadas y control preventivo en CI).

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

## Retirada y control del artefacto (2026-12-19, autorizado por el propietario)

- Retirado el asset `gtm-backend-1.1.0.jar` de la release `v1.1.0`; la descarga
  directa responde HTTP 404. Se conservan la release, el tag y un aviso en sus
  notas. Hasta la retirada GitHub contabilizaba 7 descargas, por lo que las
  credenciales deben considerarse expuestas.
- El propietario conserva una copia privada fuera de Git para su revisión
  (SHA-256 `701a532ea976941cd81c5f920fa204fc0ad0c786d2a042331426dcbaac1a3f0e`).
  No debe redistribuirse.
- Los cuatro valores OAuth (identificadores y secretos) del JAR no aparecen en
  el historial Git del repositorio.
- `v1.0.0` y `v1.1.1` no contienen secretos OAuth. Los tres JAR históricos
  empaquetaban valores por defecto de base de datos y `jwt.secret` en
  `application-example.properties`; ya eran públicos en el historial Git, así
  que no deben usarse en ningún entorno.
- CI inspecciona el JAR empaquetado con `scripts/check_jar_secrets.py` y falla
  ante valores o valores por defecto de claves secretas y ante ficheros `.env`
  o de claves. Cubre la configuración `application*` del artefacto, no es un
  escáner general de secretos.

## Cierre (2026-12-20)

- El propietario confirma la rotación de las credenciales OAuth de Google y
  GitHub y da por cerrado el incidente. El Client ID de GitHub se conserva: es un
  identificador público.
- La rotación se realizó en las consolas de los proveedores y no se verificó de
  forma independiente desde este repositorio.
- La configuración local revisada (`.env` y
  `config/application-local.properties`) no usa ningún secreto ni valor por
  defecto expuesto. Otros entornos no se revisaron.
- El propietario no comunicó hallazgos de actividad no reconocida en los
  proveedores.
- Los valores por defecto históricos siguen siendo públicos en Git y no deben
  usarse en ningún entorno.

## Verificación del repositorio

- Escaneo de los archivos modificados y del JAR empaquetado sin coincidencias
  con patrones de secretos.
- `git check-ignore` confirma `.env`, `config/application-local.properties` y
  credenciales locales ignoradas.
- No se han encontrado credenciales activas en el historial reciente; falta un
  escaneo especializado completo del historial y de artefactos distribuidos.
