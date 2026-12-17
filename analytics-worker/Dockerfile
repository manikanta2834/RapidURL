FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /build

COPY analytics-worker/pom.xml pom.xml
COPY analytics-worker/src src
RUN mvn package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache wget && \
    addgroup -S appgroup && \
    adduser -S appuser -G appgroup

COPY --from=builder /build/target/*.jar worker.jar
RUN chown appuser:appgroup worker.jar

USER appuser
EXPOSE 8081

ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/worker.jar"]
