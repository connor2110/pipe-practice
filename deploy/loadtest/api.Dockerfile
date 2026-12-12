# The API for the load test only (deploy/loadtest/README.md): the API's own image, unchanged, with the
# load test's sign-in jar (loadtest/) beside it. Built from the repository's root by
# compose.loadtest.yaml; never published, never pulled by the server.
#
# The API's image runs "java -jar /app/app.jar", which loads only what's inside app.jar. This one runs
# the same jar through Spring Boot's PropertiesLauncher, whose loader.path adds /app/loadtest/ to the
# classpath, so LoadTestSignInAutoConfiguration is found. It then still waits for BIRL_LOADTEST=yes.
ARG API_IMAGE

FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /src
COPY gradlew settings.gradle.kts ./
COPY gradle gradle
COPY buildSrc buildSrc
RUN ./gradlew --no-daemon --version
COPY engine engine
COPY cli cli
COPY api api
COPY loadtest loadtest
# Tried up to three times, as the API's own image is (Gradle's plugin portal sometimes says "not found").
RUN for try in 1 2 3; do \
      if [ "$try" = 1 ]; then refresh=""; else refresh="--refresh-dependencies"; sleep 15; fi; \
      ./gradlew --no-daemon $refresh :loadtest:jar && exit 0; \
      echo "Gradle failed (try $try of 3)"; \
    done; exit 1

FROM ${API_IMAGE}
COPY --from=build /src/loadtest/build/libs/loadtest.jar /app/loadtest/loadtest.jar
ENTRYPOINT ["java", "-cp", "/app/app.jar", "-Dloader.path=/app/loadtest", "org.springframework.boot.loader.launch.PropertiesLauncher"]
