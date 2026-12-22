# eclipse-temurin:21-jdk
FROM eclipse-temurin@sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d AS build
WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN chmod +x gradlew \
    && ./gradlew --no-daemon dependencies

COPY config ./config
COPY src ./src
RUN ./gradlew --no-daemon checkstyleMain checkstyleTest spotlessCheck bootJar

# eclipse-temurin:21-jre-alpine
FROM eclipse-temurin@sha256:5d7689f47d670aca766b9503a70bccc2d73b4eb9221ae8f714ae958313c4ce70
WORKDIR /app
RUN apk upgrade --no-cache \
    && addgroup -S -g 10001 appuser \
    && adduser -S -u 10001 -G appuser appuser
COPY --from=build /workspace/build/libs/*.jar /app/app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
