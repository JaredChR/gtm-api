# syntax=docker/dockerfile:1@sha256:572cebbc2b15e6f84c077742952674889cb63cd5e9b80abdffcbe587b6f19183

FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS builder
WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -DskipTests dependency:go-offline

COPY src src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:25-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a AS runtime

ENV SERVER_PORT=2828
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
ENV UPLOAD_DIR=/app/uploads

WORKDIR /app

# La versión de curl debe seguir las actualizaciones de la imagen base:
# fijarla a un paquete de una release anterior de Ubuntu rompía el build.
# hadolint ignore=DL3008
RUN addgroup --system spring && adduser --system --ingroup spring --home /app spring \
    && apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

COPY --from=builder /workspace/target/*.jar /app/app.jar

RUN mkdir -p "${UPLOAD_DIR}" && chown -R spring:spring /app

USER spring

EXPOSE 2828

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 CMD curl -fsS http://localhost:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["sh","-c","exec java ${JAVA_OPTS} -Dserver.port=${SERVER_PORT} -Dspring.servlet.multipart.location=${UPLOAD_DIR} -jar /app/app.jar"]
