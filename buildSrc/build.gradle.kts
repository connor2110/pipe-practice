plugins {
    `kotlin-dsl`
}

// Maven Central first, as in settings.gradle.kts: the portal only for plugin markers it alone has.
repositories {
    mavenCentral()
    gradlePluginPortal()
}
