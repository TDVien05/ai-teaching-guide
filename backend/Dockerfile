# syntax=docker/dockerfile:1

# ---- Build stage: JDK 25 + Maven Wrapper (no Maven needed on the host) ----
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /workspace

# Copy the wrapper and pom first to cache dependencies.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw \
    && ./mvnw -B -ntp -q dependency:go-offline

COPY src src
RUN ./mvnw -B -ntp -DskipTests package \
    && cp target/app.jar /workspace/app.jar

# ---- Runtime stage: JRE 25; Java runs as the non-root "app" user ----
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

# BusyBox wget ships with Alpine (used by the healthcheck).
# fontconfig + DejaVu: PDFBox needs system fonts to render PDF pages (substitute fonts when the PDF embeds none).
# su-exec: the entrypoint drops from root to "app".
RUN apk add --no-cache fontconfig ttf-dejavu su-exec \
    && addgroup -S app && adduser -S -G app app \
    && mkdir -p /app/uploads && chown -R app:app /app

COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar
COPY docker-entrypoint.sh /app/docker-entrypoint.sh
RUN sed -i 's/\r$//' /app/docker-entrypoint.sh && chmod 755 /app/docker-entrypoint.sh

# No USER here on purpose: the entrypoint needs root to fix the volume's ownership before it switches to "app".
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.awt.headless=true -Djava.security.egd=file:/dev/./urandom" \
    UPLOAD_DIR=/app/uploads
EXPOSE 8080

ENTRYPOINT ["/app/docker-entrypoint.sh"]
