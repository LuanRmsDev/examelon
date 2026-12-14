plugins {
    id("examelon.client-compose")
}

// One feature: its state, intents, ViewModel and screen. It sees the domain and the design system, never the data
// module and never another feature (the shell wires them together).
kotlin {
    android { namespace = "app.examelon.feature.listenrepeat" }

    sourceSets {
        commonMain.dependencies {
            api(projects.domain)
            api(projects.core.common)
            api(projects.core.ui)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }
    }
}
