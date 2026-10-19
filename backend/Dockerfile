# syntax=docker/dockerfile:1

# ---- Build stage: JDK 21 + Maven Wrapper (không cần Maven trên máy host) ----
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace

# Copy wrapper + pom trước để cache dependencies.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw \
    && ./mvnw -B -ntp -q dependency:go-offline

COPY src src
RUN ./mvnw -B -ntp -DskipTests package \
    && cp target/app.jar /workspace/app.jar

# ---- Runtime stage: JRE 21, non-root ----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# BusyBox wget có sẵn trong Alpine (dùng cho healthcheck).
# fontconfig + DejaVu: PDFBox cần font hệ thống để render trang PDF (dùng font thay thế khi PDF không nhúng font).
RUN apk add --no-cache fontconfig ttf-dejavu \
    && addgroup -S app && adduser -S -G app app \
    && mkdir -p /app/uploads && chown -R app:app /app

COPY --from=build --chown=app:app /workspace/app.jar /app/app.jar

USER app
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.awt.headless=true -Djava.security.egd=file:/dev/./urandom" \
    UPLOAD_DIR=/app/uploads
EXPOSE 8080

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
