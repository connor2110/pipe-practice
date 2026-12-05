plugins {
    // Lets Gradle download the Java toolchain the build asks for, if it isn't installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "pipe-practice"

include("engine", "cli", "api")
