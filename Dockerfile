# =============================================================================
# Multi-stage Dockerfile for merrt-api-service
#
# Two build modes:
#   - JVM mode  (default): smaller layered image with HotSpot runtime, ~75MB image,
#                          ~200MB RSS, ~5s boot.
#   - Native mode (--target native): GraalVM static binary, ~70MB image,
#                          ~60MB RSS, sub-100ms boot. Builds slower (~3-5 min).
#
# Build commands:
#   docker build -t merrt/api-service:latest .                # JVM mode
#   docker build -t merrt/api-service:native --target native . # Native mode
#
# Run:
#   docker run -p 8080:8080 merrt/api-service:latest
# =============================================================================

# -----------------------------------------------------------------------------
# Stage 1: Maven build (shared by both modes)
# -----------------------------------------------------------------------------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
RUN ./mvnw -B dependency:resolve dependency:resolve-plugins -q
COPY src src
RUN ./mvnw -B -DskipTests package && \
    cp target/merrt-api-service-*.jar target/app.jar

# -----------------------------------------------------------------------------
# Stage 2: JVM-mode layered runtime (default target)
# -----------------------------------------------------------------------------
FROM eclipse-temurin:21-jre AS jvm

RUN apt-get update && apt-get install -y --no-install-recommends wget && \
    rm -rf /var/lib/apt/lists/* && \
    groupadd --system --gid 1001 merrt && \
    useradd  --system --uid 1001 --gid merrt --no-create-home --shell /sbin/nologin merrt

WORKDIR /app
COPY --from=build --chown=merrt:merrt /workspace/target/app.jar /app/app.jar

USER merrt
EXPOSE 8080

# Tuned for ~256MB containers — adjust -Xmx for your home server
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:InitialRAMPercentage=50 \
    -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=30s --timeout=3s --retries=3 --start-period=40s \
    CMD wget -q -O- http://localhost:8080/telco-api/_meta/info > /dev/null || exit 1

ENTRYPOINT ["java","-jar","/app/app.jar"]

# -----------------------------------------------------------------------------
# Stage 3: GraalVM native build (opt-in via --target native)
# -----------------------------------------------------------------------------
FROM ghcr.io/graalvm/native-image-community:21 AS native-build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw
COPY src src
RUN microdnf install -y findutils && \
    ./mvnw -B -Pnative -DskipTests native:compile && \
    cp target/merrt-api-service /workspace/merrt-api-service-native

# -----------------------------------------------------------------------------
# Stage 4: Minimal native runtime — ~70MB image, <100MB RSS at runtime
# -----------------------------------------------------------------------------
FROM debian:12-slim AS native

RUN groupadd --system --gid 1001 merrt && \
    useradd  --system --uid 1001 --gid merrt --no-create-home --shell /sbin/nologin merrt && \
    apt-get update && apt-get install -y --no-install-recommends wget ca-certificates && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY --from=native-build --chown=merrt:merrt /workspace/merrt-api-service-native /app/merrt-api-service
RUN chmod +x /app/merrt-api-service

USER merrt
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --retries=3 --start-period=3s \
    CMD wget -q -O- http://localhost:8080/telco-api/_meta/info > /dev/null || exit 1

ENTRYPOINT ["/app/merrt-api-service"]
