# syntax=docker/dockerfile:1

# ============================================================
# Stage 1: BUILD - compiles and packages the app with Maven
# ============================================================
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Copy pom.xml first to cache dependencies
COPY pom.xml .

# Download dependencies with retry to handle Maven Central HTTP 429
RUN --mount=type=cache,target=/root/.m2 \
    set -eu; \
    for attempt in 1 2 3 4 5; do \
        echo "Maven dependency download attempt ${attempt}/5"; \
        if mvn -B -ntp dependency:go-offline; then \
            echo "Maven dependencies downloaded successfully."; \
            exit 0; \
        fi; \
        if [ "$attempt" -lt 5 ]; then \
            delay=$((attempt * 30)); \
            echo "Maven download failed. Retrying in ${delay} seconds..."; \
            sleep "$delay"; \
        fi; \
    done; \
    echo "Maven dependency download failed after 5 attempts."; \
    exit 1

# Copy application sources
COPY src ./src

# Package application with retry
RUN --mount=type=cache,target=/root/.m2 \
    set -eu; \
    for attempt in 1 2 3 4 5; do \
        echo "Maven package attempt ${attempt}/5"; \
        if mvn -B -ntp clean package -DskipTests; then \
            cp target/*.jar /build/app.jar; \
            echo "Application packaged successfully."; \
            exit 0; \
        fi; \
        if [ "$attempt" -lt 5 ]; then \
            delay=$((attempt * 30)); \
            echo "Maven package failed. Retrying in ${delay} seconds..."; \
            sleep "$delay"; \
        fi; \
    done; \
    echo "Maven package failed after 5 attempts."; \
    exit 1

# ============================================================
# Stage 2: RUNTIME - JRE only, no Maven, no sources, no JDK
# ============================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

# Run as a non-root user
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring

WORKDIR /app
COPY --from=build --chown=spring:spring /build/app.jar app.jar

EXPOSE 8080

# Database configuration is injected at runtime
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"

# Keep Java as PID 1 for clean SIGTERM handling
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
