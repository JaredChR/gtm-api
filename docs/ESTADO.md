# Estado del proyecto

Última revisión: 2027-01-01, sobre `main` en `31c40c4` (#108). Cambio en curso:
actualización de dependencias (rama `fix/dependencias-2027-01`, PR sin abrir).

## Arquitectura

- API REST con Java 21, Spring Boot 4.2, MySQL 8.4 y Flyway (migraciones V1 a
  V12).
- API web v2 con cookies `HttpOnly` y CSRF; v1 con `Bearer` en coexistencia
  (ADR-0001, ADR-0002).
- JWT HS256 con Nimbus (ADR-0014). Imagen de ejecución Temurin sobre Alpine.

## Versión

- `2.0.0`, emparejada con `gtm-frontend` 1.0.0. Sin despliegue público.

## Dependencias

- Versiones gestionadas por el BOM de Spring Boot salvo las declaradas en
  `pom.xml`.
- Digests de las imágenes en `docs/operations/supply-chain.md`.

## Pendientes

- Retirada de la API v1 prevista para el 2027-04-20 (ADR-0010).
- Decidir la versión mayor Flyway 13.
