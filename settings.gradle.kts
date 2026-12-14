rootProject.name = "examelon"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("build-logic") // the convention plugins every module applies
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
// The client, split by what a piece of code is. Dependencies point one way: composeApp -> feature -> domain -> core; data -> domain.
include(":core:common")  // ApiClient, the config, the audio and storage contracts and their platform code
include(":core:ui")      // the design system: theme, components, fonts
include(":core:ads")     // the ad manager and the platform ad networks
include(":domain")       // the rules and the interfaces they need (backends, repositories), by feature
include(":data")         // the implementations of those interfaces: the Examelon API and Supabase
include(":feature:auth")
include(":feature:exercises")
include(":feature:listening")
include(":feature:listenrepeat")
include(":feature:mocktest")
include(":feature:placement")
include(":feature:plan")
include(":feature:profile")
include(":feature:progress")
include(":feature:review")
include(":feature:settings")
include(":feature:speaking")
include(":server")      // Ktor backend: the application, the composition root (see server/CLAUDE.md)
// The backend, split by what a piece of code is. Dependencies point one way: feature and data -> domain -> core.
include(":server:core")      // pure Kotlin shared by every module: errors, the signed-in user
include(":server:platform")  // Ktor plumbing every route module shares: sign-in check, rate limits
include(":server:domain")    // models, ports (interfaces) and rules, by feature. No Ktor, no JDBC, no S3
include(":server:data")      // adapters: PostgreSQL, the R2 bucket, Supabase Auth, the speech recognizer, migrations
include(":server:feature:admin")
include(":server:feature:billing")
include(":server:feature:exercises")
include(":server:feature:listening")
include(":server:feature:listenrepeat")
include(":server:feature:mock")
include(":server:feature:placement")
include(":server:feature:plan")
include(":server:feature:profile")
include(":server:feature:results")
include(":server:feature:speaking")
