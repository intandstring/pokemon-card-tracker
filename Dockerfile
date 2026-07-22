# --- Stage 1: build the React bundle ---
FROM node:22-alpine AS frontend
WORKDIR /frontend

# Copy manifests first so `npm ci` is cached until dependencies actually change.
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build

# --- Stage 2: build the Spring Boot jar ---
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /backend

COPY backend/pom.xml ./
RUN mvn -B dependency:go-offline

COPY backend/src ./src
# The bundle is served by Spring from the classpath, so it has to be in place before
# the jar is packaged.
COPY --from=frontend /frontend/dist ./src/main/resources/static
# Tests need Docker (Testcontainers), which is not available inside the image build.
RUN mvn -B package -DskipTests

# --- Stage 3: runtime ---
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Don't run as root.
RUN addgroup -S app && adduser -S app -G app
COPY --from=backend /backend/target/*.jar app.jar
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
