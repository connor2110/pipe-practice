// The recommendation engine: plain Java with no dependencies, no clock and no database.
plugins {
    id("java-conventions")
    `java-library`
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.jqwik)
    testImplementation(libs.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
}
