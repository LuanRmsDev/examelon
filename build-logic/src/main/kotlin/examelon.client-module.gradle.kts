// The build every client module shares: Kotlin Multiplatform for Android, iOS and the browser.
//
//   plugins { id("examelon.client-module") }
//   kotlin { android { namespace = "app.examelon.domain" } }
//
// Modules that draw screens apply `examelon.client-compose` as well.
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val catalog = extensions.getByType<VersionCatalogsExtension>().named("libs")

kotlin {
    jvmToolchain(17)

    android {
        // Compose 1.13 and its AndroidX libraries are built against the 37.1 platform.
        compileSdk {
            version = release(catalog.findVersion("android-compileSdk").get().requiredVersion.toInt()) { minorApiLevel = 1 }
        }
        minSdk = catalog.findVersion("android-minSdk").get().requiredVersion.toInt()
        withHostTest {}
    }
    iosArm64()
    iosSimulatorArm64()
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets.getByName("commonTest").dependencies {
        implementation(catalog.findLibrary("kotlin-test").get())
        implementation(catalog.findLibrary("kotlinx-coroutines-test").get())
    }
}

