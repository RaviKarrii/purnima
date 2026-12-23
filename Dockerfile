# syntax=docker/dockerfile:1

# Build stage.
# Pinned to the build platform so `docker buildx build --platform linux/amd64,linux/arm64`
# compiles the JAR once: the artifact is architecture independent (Swiss Ephemeris here is the
# pure-Java thmac port, with no JNI natives), so only the runtime base image needs the target arch.
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-25 AS build

WORKDIR /app

# Resolve dependencies in their own layer so source changes do not re-download the world.
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline

COPY src ./src
RUN mvn -B -ntp clean package -DskipTests=true

# Runtime stage.
FROM eclipse-temurin:25-jre

# Small, memory-friendly defaults for a 256-512 MB container. Override JAVA_OPTS at deploy time
# (e.g. -XX:MaxRAMPercentage=75 or a different GC) without rebuilding the image.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError -XX:+UseSerialGC" \
    PURNIMA_LOG_FILE=/tmp/purnima.log \
    PORT=8080

# Run as an unprivileged user. curl is installed explicitly because the HEALTHCHECK below needs
# it and the current eclipse-temurin JRE base does not ship curl or wget (the JDK 21 base did).
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app \
    && useradd --system --gid app --home-dir /app --shell /usr/sbin/nologin app

WORKDIR /app

COPY --from=build /app/target/purnima-1.0.0.jar app.jar

RUN chown -R app:app /app
USER app

EXPOSE 8080

# /actuator/health/readiness is exposed by the actuator starter (probes enabled in
# application.properties) and is not behind the optional API key.
HEALTHCHECK --interval=30s --timeout=5s --start-period=25s --retries=3 \
    CMD curl -fsS "http://127.0.0.1:${PORT}/actuator/health/readiness" || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]