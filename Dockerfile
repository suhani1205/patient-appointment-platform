# syntax=docker/dockerfile:1
# ──────────────────────────────────────────────────────────────────────────────
# Multi-stage build — one Dockerfile for all three services.
# Usage:
#   docker build --build-arg MODULE=appointment-service -t appointment-service .
#   docker build --build-arg MODULE=notification-service -t notification-service .
#   docker build --build-arg MODULE=billing-service      -t billing-service .
# ──────────────────────────────────────────────────────────────────────────────

ARG MODULE

# ── Stage 1: build ────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-25 AS build

ARG MODULE

WORKDIR /workspace

# Copy parent POM first (layer-cache friendly)
COPY pom.xml .

# Copy all module POMs so Maven can resolve the reactor
COPY common/pom.xml          common/pom.xml
COPY appointment-service/pom.xml  appointment-service/pom.xml
COPY notification-service/pom.xml notification-service/pom.xml
COPY billing-service/pom.xml      billing-service/pom.xml

# Resolve all dependencies (cached as long as POMs don't change)
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:go-offline -B -q

# Copy full source
COPY common/             common/
COPY appointment-service/ appointment-service/
COPY notification-service/ notification-service/
COPY billing-service/     billing-service/

# Build only the requested module (and its upstream dependencies via -am)
RUN --mount=type=cache,target=/root/.m2 \
    mvn -pl ${MODULE} -am package -DskipTests -B -q

# ── Stage 2: runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:25-jre AS runtime

ARG MODULE

# Non-root user
RUN groupadd --system appgroup && useradd --system --gid appgroup appuser

WORKDIR /app

COPY --from=build /workspace/${MODULE}/target/*.jar app.jar

RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
