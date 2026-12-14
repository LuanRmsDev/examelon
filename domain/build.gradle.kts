plugins {
    id("examelon.client-module")
}

// The rules and the interfaces they need (backends, repositories), by feature. No Compose, no Ktor, no Supabase: only
// what is pure Kotlin, so every platform and every test can use it.
kotlin {
    android { namespace = "app.examelon.domain" }

    sourceSets {
        commonMain.dependencies {
            api(projects.shared)
            api(projects.core.common)
        }
    }
}
