FROM gradle:8-jdk17 AS build
WORKDIR /workspace
COPY gradle gradle
COPY gradlew settings.gradle build.gradle gradle.properties ./
COPY common common
COPY observability observability
COPY parallel-sort parallel-sort
COPY contract-service contract-service
COPY report-service report-service
COPY file-service file-service
COPY gateway gateway
USER root
RUN chmod +x gradlew && ./gradlew :contract-service:bootJar -x test --no-daemon

FROM eclipse-temurin:17-jre
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /workspace/contract-service/build/libs/contract-service.jar /app/app.jar
ENV JAVA_TOOL_OPTIONS=-Xmx1g
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
