# =============================================================================
# CareerPilot AI — Production Multi-Stage Dockerfile (Same-Origin React + Boot)
# Target: Render Free Web Service (512 MB RAM) + TiDB Cloud Starter (TLS)
# Build context: project root (.)
# =============================================================================

# --- Stage 1: Build React production bundle (same-origin relative /api calls) ---
FROM node:22-alpine AS frontend-build
WORKDIR /frontend

COPY frontend-react/package.json frontend-react/package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY frontend-react/ ./
# Leave VITE_API_BASE_URL unset so apiClient uses same-origin relative URLs in production.
ENV VITE_API_BASE_URL=""
RUN npm run build

# --- Stage 2: Build Spring Boot executable JAR with React static assets ---
FROM maven:3.9.9-eclipse-temurin-21 AS backend-build
WORKDIR /backend

COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline

COPY backend/src ./src
COPY --from=frontend-build /frontend/dist ./src/main/resources/static

RUN mvn -B -DskipTests package

# --- Stage 3: Minimal non-root Java 21 LTS runtime ---
FROM eclipse-temurin:21-jre-jammy AS runtime
WORKDIR /app

# Create unprivileged system user for runtime execution.
RUN groupadd --system careerpilot \
    && useradd --system --gid careerpilot --no-create-home --shell /usr/sbin/nologin careerpilot

COPY --from=backend-build --chown=careerpilot:careerpilot /backend/target/careerpilot-backend-*.jar /app/app.jar

USER careerpilot

ENV SPRING_PROFILES_ACTIVE=prod \
    PORT=10000 \
    JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=60.0 -XX:InitialRAMPercentage=30.0 -XX:+UseSerialGC -Xss512k -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

EXPOSE 10000

# Render polls /actuator/health externally via its Web Service health check setting.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
