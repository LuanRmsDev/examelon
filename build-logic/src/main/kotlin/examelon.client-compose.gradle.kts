// Adds Compose to a client module (see examelon.client-module).
plugins {
    id("examelon.client-module")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

kotlin {
    sourceSets.getByName("commonMain").dependencies {
        implementation(catalog.findLibrary("compose-runtime").get())
        implementation(catalog.findLibrary("compose-foundation").get())
        implementation(catalog.findLibrary("compose-ui").get())
        implementation(catalog.findLibrary("compose-material3").get())
        implementation(catalog.findLibrary("compose-ui-tooling-preview").get())
    }
    sourceSets.getByName("androidMain").dependencies {
        // Lets Android Studio render the @Preview functions.
        implementation(catalog.findLibrary("compose-ui-tooling").get())
    }
}
