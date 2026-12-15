plugins {
    id("examelon.client-compose")
}

kotlin {
    android {
        namespace = "app.examelon.ui"
        androidResources { enable = true }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.material3)
            api(libs.compose.ui.tooling.preview)
            api(projects.shared)
            implementation(libs.compose.resources)
            api(libs.ktor.client.core)
        }
    }
}

compose.resources {
    packageOfResClass = "app.examelon.ui.resources"
    generateResClass = always
}
