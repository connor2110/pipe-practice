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
# The tests run in CI; this only packages the API. Tried up to three times: the Gradle plugin
# portal sometimes answers "not found" for a plugin it has (three of CI's image builds on 11 Dec
# 2026), and a later try fetches afresh rather than trusting that answer.
RUN for try in 1 2 3; do \
      if [ "$try" = 1 ]; then refresh=""; else refresh="--refresh-dependencies"; sleep 15; fi; \
      ./gradlew --no-daemon $refresh :api:bootJar && exit 0; \
      echo "Gradle failed (try $try of 3)"; \
    done; exit 1

FROM eclipse-temurin:25-jre-noble
RUN useradd --system --uid 10001 birl
WORKDIR /app
COPY --from=build /src/api/build/libs/api.jar app.jar
USER birl
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
