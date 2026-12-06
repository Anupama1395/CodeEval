# One Dockerfile for all three services; docker-compose passes the service name.
# Stage 1 builds the jar with the Gradle wrapper, stage 2 runs it on a JRE.
FROM eclipse-temurin:26-jdk AS build
WORKDIR /src
COPY . .
ARG SERVICE
RUN ./gradlew --no-daemon -q ":${SERVICE}:bootJar"

FROM eclipse-temurin:26-jre
ARG SERVICE
WORKDIR /app
COPY --from=build "/src/${SERVICE}/build/libs/${SERVICE}-1.0.0.jar" app.jar
ENTRYPOINT ["java", "-Xmx256m", "-jar", "app.jar"]
