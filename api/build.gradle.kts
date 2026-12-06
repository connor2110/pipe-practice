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
    testRuntimeOnly(libs.junit.platform.launcher)
}
