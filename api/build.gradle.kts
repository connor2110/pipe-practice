// The REST API: Spring Boot over the engine, with PostgreSQL (JPA + Flyway).
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("java-conventions")
    alias(libs.plugins.spring.boot)
}

dependencies {
    // Spring Boot's own list of versions, for everything below without one.
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    testImplementation(platform(SpringBootPlugin.BOM_COORDINATES))

    implementation(project(":engine"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.security)
    // Timings inside the app (builder note 51, C): on a port of its own, never public.
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.oauth2.client)
    implementation(libs.spring.boot.starter.session.jdbc)
    implementation(libs.springdoc.webmvc.ui)
    // The assistant (PLAN.md release 6): Claude through Anthropic's own Java SDK.
    implementation(libs.anthropic.java)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)

    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.starter.data.jpa.test)
    testImplementation(libs.spring.boot.starter.security.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.embedded.postgres)
    // Package rules (builder note 51, D).
    testImplementation(libs.archunit.junit5)
    testImplementation(platform(libs.embedded.postgres.binaries))
    testRuntimeOnly(libs.junit.platform.launcher)
}

// The model test (docs/MODEL-TEST.md) calls Claude for real and costs money: never with the other
// tests, only when asked for by name, and every time it's asked for.
tasks.test {
    useJUnitPlatform {
        excludeTags("model-eval")
    }
}

val modelEval by tasks.registering(Test::class) {
    description = "Runs the assistant against the model test set (needs ANTHROPIC_API_KEY; the PostgreSQL 18 container where Docker runs, else embedded PostgreSQL 17)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("model-eval")
    }
    outputs.upToDateWhen { false }
    testLogging {
        showStandardStreams = true
    }
}
