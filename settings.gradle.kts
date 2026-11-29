rootProject.name = "celium-music"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    // All our plugins (Kotlin, Compose, AGP, SQLDelight) are on Google Maven or Maven Central;
    // the Gradle plugin portal isn't needed and was an extra point of failure.
    repositories {
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

include(
    ":apps:android",
    ":apps:desktop",
    ":shared",
    ":sources:ytmusic",
    ":sources:spotify",
    ":sources:lyrics",
)
