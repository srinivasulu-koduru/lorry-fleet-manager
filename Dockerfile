# ==============================================================================
# BHP Logistics Fleet Manager - Root Dockerfile
# Multi-stage production build from repository root
# Tuned for Voroa Free Nano (512 MB RAM limit)
# ==============================================================================

# --- Stage 1: Build the Application JAR ---
FROM eclipse-temurin:21-jdk-jammy AS builder
WORKDIR /workspace

# Copy Maven wrapper and POM from backend directory
COPY backend/.mvn/ .mvn/
COPY backend/mvnw backend/pom.xml ./
RUN chmod +x ./mvnw && ./mvnw dependency:go-offline -B

# Copy application source code, compile production JAR, and unpack via Spring Boot tools for faster cold start
COPY backend/src/ ./src/
RUN ./mvnw clean package -DskipTests -B && \
    java -Djarmode=tools -jar /workspace/target/*.jar extract --destination /workspace/target/extracted --application-filename app.jar

# --- Stage 2: Minimal Production Runtime ---
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Install curl in runtime stage for reliable container healthchecks
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*

# Create a non-root system user and group for security
RUN groupadd -r appgroup && useradd -r -g appgroup -d /app -s /sbin/nologin appuser

# Create directory for file uploads and copy unpacked Spring Boot application
RUN mkdir -p /app/uploads/documents
COPY --from=builder --chown=appuser:appgroup /workspace/target/extracted/ /app/
RUN chown -R appuser:appgroup /app

# JVM memory & fast cold-start configuration for 512 MB RAM container:
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=40.0 -XX:+UseSerialGC -XX:+TieredCompilation -XX:TieredStopAtLevel=1 -Djava.security.egd=file:/dev/./urandom -XX:+ExitOnOutOfMemoryError"
ENV PORT=8080

EXPOSE 8080

USER appuser

# Production container healthcheck using lightweight /api/health endpoint
# --start-period=90s accommodates Java 21 Spring Boot cold start and SSL connection in constrained containers
HEALTHCHECK --interval=10s --timeout=5s --start-period=180s --retries=10 \
  CMD curl -f http://localhost:${PORT:-8080}/api/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
