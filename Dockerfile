# The API as a container image: built with the JDK, run on the JRE as a non-root user.

FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /src
# Gradle's wrapper and build logic first, so a code change doesn't fetch Gradle again.
COPY gradlew settings.gradle.kts ./
COPY gradle gradle
COPY buildSrc buildSrc
RUN ./gradlew --no-daemon --version
COPY engine engine
COPY cli cli
COPY api api
# The tests run in CI; this only packages the API.
RUN ./gradlew --no-daemon :api:bootJar

FROM eclipse-temurin:25-jre-noble
RUN useradd --system --uid 10001 birl
WORKDIR /app
COPY --from=build /src/api/build/libs/api.jar app.jar
USER birl
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
