# syntax=docker/dockerfile:1@sha256:572cebbc2b15e6f84c077742952674889cb63cd5e9b80abdffcbe587b6f19183

# La imagen oficial trae Maven instalado y evita descargar la distribución en cada build.
FROM maven:3.10.3-eclipse-temurin-21@sha256:f730a52ec8fe6a7d1de467e7e06f5dc002691ef6c631ef6b7fb166f56b6e1ba2 AS builder
WORKDIR /workspace

COPY pom.xml ./
RUN mvn -B -DskipTests dependency:go-offline

COPY src src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b AS runtime

ENV SERVER_PORT=2828
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
ENV UPLOAD_DIR=/app/uploads

WORKDIR /app

# Aplicar parches de seguridad de la imagen base (por ejemplo libc6) y
# mantener curl actualizado sin fijar una versión de paquete de una release
# anterior de Ubuntu que rompería el build. Se retira pebble (servidor ACME de
# pruebas de la imagen base) porque el runtime no lo utiliza.
# hadolint ignore=DL3008
RUN addgroup --system spring && adduser --system --ingroup spring --home /app spring \
    && apt-get update \
    && apt-get upgrade -y --no-install-recommends \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /usr/bin/pebble /var/lib/pebble \
    && rm -rf /var/lib/apt/lists/*

COPY --from=builder /workspace/target/*.jar /app/app.jar

RUN mkdir -p "${UPLOAD_DIR}" && chown -R spring:spring /app

USER spring

EXPOSE 2828

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 CMD curl -fsS http://localhost:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["sh","-c","exec java ${JAVA_OPTS} -Dserver.port=${SERVER_PORT} -Dspring.servlet.multipart.location=${UPLOAD_DIR} -jar /app/app.jar"]
