rootProject.name = "examelon"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":shared")      // KMP: domain models, validation, objective scoring, API types
include(":composeApp")  // KMP: Compose UI shared by Android and iOS
include(":androidApp")  // Android application entry point
include(":server")      // Ktor backend
