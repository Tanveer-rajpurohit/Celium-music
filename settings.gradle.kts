rootProject.name = "celium-music"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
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
