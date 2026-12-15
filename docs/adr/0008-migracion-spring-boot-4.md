# ADR-0008 - Migración a Spring Boot 4.2 y Jackson 3

- Estado: Aceptado
- Fecha: 2026-12-15
- Tarea: `GTM-DEP-004`

## Contexto

Spring Boot 3.5.16 requería actualizaciones de plataforma para seguir en una
línea OSS mantenida. Boot 4 introduce modularización de starters y
auto-configuraciones, Spring Framework 7, Spring Security 7, Hibernate 7,
Jackson 3 como mapeador JSON predeterminado y cambios en las clases de salud
de Actuator. La API debía conservar sin regresiones el contrato v2 basado en
cookies/CSRF, las fechas ISO-8601 UTC con sufijo `Z`, la API v1 y el contrato
OpenAPI publicado.

## Decisión

- **Plataforma:** `spring-boot-starter-parent` 4.2.0 con Java 21. Se
  actualizan Spring Framework 7.1, Spring Security 7.2, Hibernate ORM 7.4,
  Flyway 12.11 y Springdoc OpenAPI 3.2.1 (starter webmvc-ui).
- **Jackson 3 único:** se eliminan las referencias a `com.fasterxml.jackson.databind`
  y `com.fasterxml.jackson.core` en favor de `tools.jackson.*`; las anotaciones
  permanecen en `com.fasterxml.jackson.annotation`. `JacksonTimeConfig` usa
  `JsonMapperBuilderCustomizer` y un `SimpleModule` para mantener la
  serialización UTC con `Z` y la entrada con offset o valor naive UTC. No se
  mantiene el módulo de compatibilidad `spring-boot-jackson2`.
- **DTO PATCH:** se retiran `@Builder`/`@AllArgsConstructor` de
  `ActualizarTareaRequest`. Jackson 3 detectaba ese constructor como creador
  implícito y fallaba al enlazar los indicadores `*Presente`; el DTO se crea
  con constructor vacío y setters como el resto de los DTO de entrada.
- **Starter Flyway:** se añade `spring-boot-starter-flyway` y se alinea la
  versión del plugin Maven (`flyway.version=12.11.0`) con el BOM.
- **Starter de pruebas:** se adoptan `spring-boot-starter-webmvc-test`,
  `spring-boot-starter-data-jpa-test` y `spring-boot-starter-security-test`, y
  se actualizan los imports de auto-configuración y testing a los paquetes
  `org.springframework.boot.webmvc.test.autoconfigure`,
  `org.springframework.boot.data.jpa.test.autoconfigure`,
  `org.springframework.boot.jpa.test.autoconfigure`,
  `org.springframework.boot.jdbc.test.autoconfigure` y
  `org.springframework.boot.flyway.autoconfigure`. Se eliminan las
  dependencias de Testcontainers que no se usaban.
- **Actuator:** `AdminHealthController` pasa a `HealthEndpoint` y
  `HealthDescriptor`/`CompositeHealthDescriptor` del paquete
  `org.springframework.boot.health.actuate.endpoint`; se conserva el DTO
  sanitizado sin exponer detalles internos.
- **Hibernate 7:** el filtro de tareas por etiqueta usa una subconsulta
  `EXISTS` sobre `t.etiquetas` en lugar de `JOIN FETCH` con paginación, que
  generaba SQL inválido sobre la tabla de unión en Hibernate 7. Se conserva el
  aislamiento por `usuario.id` y la carga en lotes de etiquetas.

## Consecuencias

- La API mantiene el formato JSON (fechas UTC con `Z`, DTO y códigos HTTP) y
  las pruebas unitarias, de integración, contrato OpenAPI y E2E lo verifican.
- Se simplifica el árbol de dependencias al no convivir con dos líneas de
  Jackson.
- Cualquier librería externa futura que solo acepte Jackson 2 exigirá una
  revisión explícita antes de incorporarla.
- El rollback consiste en revertir el PR de migración y desplegar la imagen
  basada en Boot 3.5.16; no hay cambios de esquema ni de contrato de datos.
- Las actualizaciones de parche de Boot 4.x se gestionan por Dependabot dentro
  de la línea 4; Java 25 y actualizaciones mayores adicionales quedan fuera de
  esta decisión.
