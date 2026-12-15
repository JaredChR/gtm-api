# Cadena de suministro y reproducibilidad (`GTM-DEP-007`)

- Fecha: 2026-12-15
- Decisión: fijar acciones de GitHub por SHA completo y bases de contenedor por
  digest, manteniendo comentarios legibles y actualización mediante Dependabot.

## Acciones fijadas

| Acción | Referencia fijada | Versión legible |
|---|---|---|
| `actions/checkout` | `11d5960a326750d5838078e36cf38b85af677262` | v4 |
| `actions/setup-java` | `cf277c60eb25467037889841efdb72551f06f6c3` | v4 |

## Imágenes fijadas

| Uso | Referencia | Digest |
|---|---|---|
| Builder API | `eclipse-temurin:21-jdk` | `sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d` |
| Runtime API | `eclipse-temurin:21-jre` | `sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b` |
| MySQL local/CI | `mysql:8.4.13` | `sha256:32e5836cf9530d670b55a27114f647c7d6bca27efacb87b47f83b41e7362c378` |
| Mailpit local | `axllent/mailpit:v1.27` | `sha256:e22dce5b36f93c77082e204a3942fb6b283b7896e057458400a4c88344c3df68` |
| Lint Dockerfile | `hadolint/hadolint:v2.12.0` | `sha256:30a8fd2e785ab6176eed53f74769e04f125afb2f74a6c52aef7d463583b6d45e` |
| Frontend Dockerfile syntax | `docker/dockerfile:1` | `sha256:572cebbc2b15e6f84c077742952674889cb63cd5e9b80abdffcbe587b6f19183` |

Los Dockerfiles usan `imagen:tag@sha256:...` para conservar legibilidad y
verificar el contenido exacto. El CI ejecuta `hadolint` con la imagen fijada y
construye la imagen de la API en cada cambio.

## Procedimiento de actualización

1. Revisar notas de versión y compatibilidad con runners/MySQL/JDK 21.
2. Resolver el nuevo SHA/digest con `git ls-remote` o
   `docker buildx imagetools inspect`.
3. Actualizar workflow/Dockerfile/compose conservando el comentario de versión.
4. Ejecutar pruebas unitarias/integración, build de imagen y smoke Compose.
5. Dependabot (ecosistemas `docker`, `github-actions`, `maven`) propone cambios
   semanales; las actualizaciones mayores requieren validación explícita.

## Limitaciones residuales

- No se incorpora aún escaneo automático de vulnerabilidades de imagen/SBOM en
  CI; queda para las tareas de seguridad/DevOps de CI y release.
- Los tags de imágenes usados en documentación histórica no se modifican.
