# ============================================================
# Unified Multi-Stage Dockerfile (Frontend + Backend + AppCDS)
# Supports Docker, Railway, Render & Cloud VPS
# ============================================================

# Stage 1: Build React + Vite Frontend Production Bundle
FROM node:20-alpine AS frontend-builder
WORKDIR /frontend
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# Stage 2: Build & Extract Spring Boot JAR
FROM maven:3.9.9-eclipse-temurin-21-alpine AS backend-builder
WORKDIR /backend
COPY backend/pom.xml backend/settings.xml ./
COPY backend/.mvn ./.mvn
COPY backend/src ./src
COPY --from=frontend-builder /frontend/dist ./src/main/resources/static
RUN mvn clean package -DskipTests -B && \
    java -Djarmode=tools -jar target/food-ordering-backend-1.0.0.jar extract --destination /extracted

# Stage 3: Minimal Production JRE Runtime with AppCDS
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
RUN mkdir -p /app/uploads/food-images && chown -R appuser:appgroup /app

COPY --from=backend-builder --chown=appuser:appgroup /extracted/ ./

USER appuser

ENV PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms128m -Xmx512m -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Dspring.jmx.enabled=false -Djava.security.egd=file:/dev/./urandom"

RUN java $JAVA_OPTS -XX:ArchiveClassesAtExit=/app/application.jsa -Dspring.context.exit=onRefresh -jar food-ordering-backend-1.0.0.jar

EXPOSE 80 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -XX:SharedArchiveFile=/app/application.jsa -Dserver.port=${PORT:-8080} -Dserver.address=0.0.0.0 -jar food-ordering-backend-1.0.0.jar"]
