# ============================================================
# Unified Multi-Stage Dockerfile (Frontend + Backend Together)
# Supports Vercel Container Runtime, Railway, Render & Docker
# ============================================================

# Stage 1: Build React + Vite Frontend Production Bundle
FROM node:20-alpine AS frontend-builder
WORKDIR /frontend
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# Stage 2: Build Spring Boot Backend with Bundled Frontend Static Assets
FROM maven:3.9.9-eclipse-temurin-21-alpine AS backend-builder
WORKDIR /backend
COPY backend/pom.xml backend/settings.xml ./
COPY backend/.mvn ./.mvn
COPY backend/src ./src
COPY --from=frontend-builder /frontend/dist ./src/main/resources/static
RUN mvn clean package -DskipTests -B

# Stage 3: Minimal Production JRE Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
RUN mkdir -p /app/uploads/food-images && chown -R appuser:appgroup /app

COPY --from=backend-builder /backend/target/food-ordering-backend-1.0.0.jar app.jar
RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 80 8080

ENV PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -Dserver.port=${PORT:-8080} -Dserver.address=0.0.0.0 -jar app.jar"]
