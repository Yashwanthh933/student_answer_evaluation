FROM node:22-bookworm-slim AS frontend-build
WORKDIR /workspace/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9.16-eclipse-temurin-25 AS backend-build
WORKDIR /workspace
COPY pom.xml ./
COPY src/ ./src/
COPY config/ ./config/
COPY --from=frontend-build /workspace/src/main/resources/static/app/ ./src/main/resources/static/app/
RUN mvn -B -Dexec.skip=true package

FROM eclipse-temurin:25-jre-noble AS runtime
WORKDIR /app
COPY --from=backend-build /workspace/target/answer-script-app-0.1.0-SNAPSHOT.jar /app/app.jar
COPY --from=backend-build /workspace/config/ /app/config/
RUN mkdir -p /app/storage

ENV APP_STORAGE_DIRECTORY=/app/storage
EXPOSE 8080
CMD ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -jar /app/app.jar --server.port=${PORT:-8080}"]
