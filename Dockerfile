# =============================================================================
# CareerPilot AI — Production Multi-Stage Dockerfile (Same-Origin React + Boot)
# Target: Render Free Web Service (512 MB RAM, 0.1 CPU) + TiDB Cloud Starter (TLS)
# Build context: project root (.)
# =============================================================================

# --- Stage 1: Build React production bundle (same-origin relative /api calls) ---
FROM node:22-alpine AS frontend-build
WORKDIR /frontend

COPY frontend-react/package.json frontend-react/package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY frontend-react/ ./
# Leave VITE_API_BASE_URL empty so apiClient uses same-origin relative URLs in production.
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

# --- Stage 3: Minimal non-root Java 21 LTS runtime tuned for 512 MB cgroup ---
FROM eclipse-temurin:21-jre-jammy AS runtime
WORKDIR /app

# Create unprivileged system user for runtime execution.
RUN groupadd --system careerpilot \
    && useradd --system --gid careerpilot --no-create-home --shell /usr/sbin/nologin careerpilot

COPY --from=backend-build --chown=careerpilot:careerpilot /backend/target/careerpilot-backend-*.jar /app/app.jar

USER careerpilot

# Memory budget targeting <= ~400-440 MB total RSS on Render Free (512 MB hard limit):
#   Heap: Xms64m / Xmx192m | Metaspace: 128m | CompressedClass: 32m
#   CodeCache (C1-only TieredStopAtLevel=1): 48m | DirectMemory: 32m
#   Thread stacks: 256k | Linux glibc arenas: MALLOC_ARENA_MAX=2
ENV SPRING_PROFILES_ACTIVE=prod \
    PORT=10000 \
    MALLOC_ARENA_MAX=2 \
    JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -Xms64m -Xmx192m -XX:MaxMetaspaceSize=128m -XX:CompressedClassSpaceSize=32m -XX:ReservedCodeCacheSize=48m -XX:MaxDirectMemorySize=32m -XX:TieredStopAtLevel=1 -XX:+UseSerialGC -Xss256k -XX:+ExitOnOutOfMemoryError -Djava.security.egd=file:/dev/./urandom"

EXPOSE 10000

# Render polls /actuator/health externally via its Web Service health check setting.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
