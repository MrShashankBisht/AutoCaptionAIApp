# syntax=docker/dockerfile:1.7

FROM eclipse-temurin:17-jdk AS builder
WORKDIR /workspace

# Copy only Gradle wrapper, catalog, and :server module (zero Android/iOS/KMP overhead)
COPY gradlew gradlew
COPY gradle/wrapper gradle/wrapper
COPY gradle/libs.versions.toml gradle/libs.versions.toml
COPY gradle.properties gradle.properties
COPY settings.server.gradle.kts settings.gradle.kts
COPY infrastructure/docker/build.server.gradle.kts infrastructure/docker/build.server.gradle.kts
COPY server server

RUN chmod +x gradlew

RUN --mount=type=cache,target=/root/.gradle/caches \
    --mount=type=cache,target=/root/.gradle/wrapper \
    ./gradlew :server:bootJar --no-daemon -x test

RUN cp server/build/libs/server-*.jar /tmp/vakedit-server.jar

FROM eclipse-temurin:17-jre-jammy AS runtime
ARG WEB_DIST_DIR=infrastructure/docker/web-dist
WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends \
      curl \
      tini \
    && rm -rf /var/lib/apt/lists/*

RUN groupadd -r -g 10001 appuser && \
    useradd -r -u 10001 -g appuser -m -d /home/appuser appuser

COPY --from=builder /tmp/vakedit-server.jar /app/app.jar
COPY ${WEB_DIST_DIR} /app/static
RUN chown -R appuser:appuser /app

USER appuser
EXPOSE 8080

ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

HEALTHCHECK --interval=15s --timeout=5s --start-period=30s --retries=5 \
  CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["/usr/bin/tini", "--"]
CMD ["sh", "-c", "exec java ${JAVA_OPTS} -jar /app/app.jar"]
