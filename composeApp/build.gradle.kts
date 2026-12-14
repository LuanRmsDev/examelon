import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    id("examelon.client-compose")
}

// The shell: it builds the app out of the other modules. Navigation, dependency injection (Koin), the tab screens and the
// platform entry points live here, and nothing else.
kotlin {
    android { namespace = "app.examelon.app" }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
                // :server uses 8080
                devServer = (devServer ?: org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig.DevServer()).copy(port = 3000)
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.shared)
            implementation(projects.core.common)
            implementation(projects.core.ui)
            implementation(projects.core.ads)
            implementation(projects.domain)
            implementation(projects.data)
            implementation(projects.feature.auth)
            implementation(projects.feature.exercises)
            implementation(projects.feature.listening)
            implementation(projects.feature.listenrepeat)
            implementation(projects.feature.mocktest)
            implementation(projects.feature.placement)
            implementation(projects.feature.plan)
            implementation(projects.feature.profile)
            implementation(projects.feature.progress)
            implementation(projects.feature.review)
            implementation(projects.feature.settings)
            implementation(projects.feature.speaking)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
            implementation(libs.androidx.navigation.compose)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(project.dependencies.platform(libs.supabase.bom))
            implementation(libs.supabase.auth)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.browser)
        }
        wasmJsTest.dependencies {
            implementation(libs.compose.ui.test)
        }
    }
}
