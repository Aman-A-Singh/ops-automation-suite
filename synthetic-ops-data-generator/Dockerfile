# Build stage
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B package -DskipTests

# Runtime stage
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup \
    && mkdir -p /app/storage/incoming /app/storage/archive /app/data \
    && chown -R appuser:appgroup /app

COPY --from=builder /build/target/synthetic-ops-data-generator-*.jar /app/app.jar

USER appuser

EXPOSE 8085

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD wget -qO- http://localhost:8085/api/generator/stats > /dev/null || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
