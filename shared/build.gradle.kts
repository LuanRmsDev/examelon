plugins {
    id("examelon.client-module")
}

kotlin {
    android { namespace = "app.examelon.shared" }
    jvm() // used by :server

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
    }
}
