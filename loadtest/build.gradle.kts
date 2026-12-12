// The load test's sign-in (deploy/loadtest/README.md): a small jar the load-test image adds to the
// API's, so many made-up pipers can sign in without Google. It is never in the production image: the
// API's image is built from engine, cli and api only, and nothing here is a dependency of the API.
plugins {
    id("java-conventions")
}

val springBoot = dependencies.platform("org.springframework.boot:spring-boot-dependencies:${libs.versions.spring.boot.get()}")

dependencies {
    // Everything it uses is in the API's own jar at run time, so none of it is packaged here.
    compileOnly(springBoot)
    compileOnly(project(":api"))
    compileOnly(libs.spring.boot.starter.webmvc)
    compileOnly(libs.spring.boot.starter.oauth2.client)

    testImplementation(springBoot)
    testImplementation(project(":api"))
    testImplementation(libs.spring.boot.starter.webmvc)
    testImplementation(libs.spring.boot.starter.oauth2.client)
    testImplementation(libs.spring.boot.starter.data.jpa)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.spring.boot.starter.security.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    // The seed the load test loads, checked against the real schema (LoadTestDatabaseTest).
    val seed = rootProject.file("deploy/loadtest/seed.sql")
    inputs.file(seed)
    systemProperty("birl.loadtest.seed", seed.absolutePath)
}
