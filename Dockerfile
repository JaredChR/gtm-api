# syntax=docker/dockerfile:1@sha256:572cebbc2b15e6f84c077742952674889cb63cd5e9b80abdffcbe587b6f19183

# La imagen oficial trae Maven instalado y evita descargar la distribución en cada build.
FROM maven:3.10.3-eclipse-temurin-21@sha256:f730a52ec8fe6a7d1de467e7e06f5dc002691ef6c631ef6b7fb166f56b6e1ba2 AS builder
WORKDIR /workspace

COPY pom.xml ./
RUN mvn -B -DskipTests dependency:go-offline

COPY src src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70 AS runtime

ENV SERVER_PORT=2828
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
ENV UPLOAD_DIR=/app/uploads

WORKDIR /app

# Aplicar los parches de seguridad publicados para la imagen base y añadir curl
# para el healthcheck, sin fijar versiones de paquete que dejan de existir en el
# repositorio de Alpine. spring conserva el UID 100 y el GID 101 de la imagen
# anterior: los volúmenes de adjuntos ya creados pertenecen a ese usuario.
# hadolint ignore=DL3018
RUN addgroup -S -g 101 spring && adduser -S -D -H -u 100 -G spring -h /app spring \
    && apk upgrade --no-cache \
    && apk add --no-cache curl

COPY --from=builder /workspace/target/*.jar /app/app.jar

RUN mkdir -p "${UPLOAD_DIR}" && chown -R spring:spring /app

USER spring

EXPOSE 2828

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 CMD curl -fsS http://localhost:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["sh","-c","exec java ${JAVA_OPTS} -Dserver.port=${SERVER_PORT} -Dspring.servlet.multipart.location=${UPLOAD_DIR} -jar /app/app.jar"]
