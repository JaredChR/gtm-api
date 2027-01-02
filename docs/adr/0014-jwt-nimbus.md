# ADR-0014 - JWT con Nimbus en lugar de JJWT

Aceptado · 2027-01-01

## Contexto

La emisión de JWT usaba JJWT 0.13.0 y la validación de recursos, Nimbus (a través
de Spring Security). `jjwt-impl` tiene un aviso de severidad alta
(CVE-2026-142242, descompresión de JWE sin límite) para el que no hay versión
publicada con la corrección. La aplicación solo usa JWS con HS256 y no configura
claves de descifrado.

## Decisión

- `JwtUtil` firma y verifica con Nimbus JOSE, que ya venía con Spring Security.
- Se retiran `jjwt-impl` y `jjwt-jackson`.
- Se conserva `jjwt-api` solo para los decodificadores Base64 de `JwtKeyUtils`.
  Su tolerancia difiere de la de `java.util.Base64` y de la de Nimbus: cambiarlos
  podría derivar otra clave a partir del mismo `JWT_KEY`.
- Solo se admite HS256, el único algoritmo que la aplicación emite y el que ya
  exigía el resource server.

## Descartado

- Esperar una versión corregida: no hay fecha.
- Ignorar el aviso: el parche no existe y el escáner seguiría marcando la imagen.
- Reimplementar la decodificación Base64: más código propio sensible para quitar
  un artefacto sin avisos.

## Consecuencias

- Mismo formato de token, claims, clave y vigencia: no se cierran sesiones y se
  puede revertir. `JwtCompatibilidadTest` fija tokens emitidos con JJWT.
- Si `jjwt-api` llegara a tener un aviso sin parche, habrá que sustituir la
  decodificación y comprobar que la clave derivada sea idéntica para cada
  formato de secreto, o rotar `JWT_KEY`.
