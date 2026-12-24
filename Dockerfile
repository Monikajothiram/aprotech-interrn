# ==============================================================================
# SmartVault Multi-Stage Dockerfile
# Stage 1: Build JAR with Maven Wrapper on Eclipse Temurin 21
# Stage 2: Minimal non-root runtime image
# ==============================================================================
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw dependency:go-offline -B

COPY src src
RUN ./mvnw clean package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

# Create dedicated non-root user and persistent storage/log directories
RUN addgroup -S smartvault && adduser -S smartvault -G smartvault \
    && mkdir -p /app/storage /app/logs \
    && chown -R smartvault:smartvault /app

COPY --from=build /build/target/smartvault-*.jar /app/smartvault.jar
RUN chown smartvault:smartvault /app/smartvault.jar

USER smartvault

ENV SERVER_PORT=8080 \
    SMARTVAULT_STORAGE_ROOT=/app/storage \
    LOG_DIR=/app/logs \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD wget --no-verbose --tries=1 --spider http://localhost:${SERVER_PORT}/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/smartvault.jar"]
