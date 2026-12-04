// A small command line over the engine: reads JSON files, prints a session, appends to the log.
plugins {
    id("java-conventions")
    application
}

dependencies {
    implementation(project(":engine"))
    implementation(libs.jackson.databind)
    implementation(libs.picocli)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.assertj)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// The tests run the command line on the sample files.
val samples = rootProject.layout.projectDirectory.dir("samples")
tasks.test {
    inputs.dir(samples)
    systemProperty("pipe-practice.samples", samples.asFile.absolutePath)
}

application {
    applicationName = "pipe-practice"
    mainClass = "io.github.connor2110.pipepractice.cli.PipePracticeCli"
}
