FROM node:22-bookworm-slim AS web
WORKDIR /web
COPY POSWeb/package.json POSWeb/package-lock.json ./
RUN npm ci --no-fund --ignore-scripts
COPY POSWeb/ ./
RUN npm run build

FROM maven:3.9.11-eclipse-temurin-21 AS backend
WORKDIR /build
COPY POSServices/pom.xml ./
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline
COPY POSServices/src ./src
COPY --from=web /web/dist ./src/main/resources/static
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-jammy AS runtime
RUN groupadd --system pos && useradd --system --gid pos --home-dir /app pos
WORKDIR /app
COPY --from=backend --chown=pos:pos /build/target/pos-services-0.1.0-SNAPSHOT.jar app.jar
USER pos
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
