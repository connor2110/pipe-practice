// Plugins from Maven Central first, and Gradle's plugin portal only for what isn't there: the portal
// rate-limits CI's runners (429 Too Many Requests), which failed the image build again and again.
pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // Lets Gradle download the Java toolchain the build asks for, if it isn't installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "pipe-practice"

include("engine", "cli", "api")

// The load test's test-only sign-in (deploy/loadtest/README.md): built and tested with the rest, but
// never part of the API's image. The image's build copies only engine, cli and api, so there it isn't
// included at all.
if (file("loadtest").isDirectory) {
    include("loadtest")
}
