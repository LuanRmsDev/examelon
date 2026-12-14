plugins {
    id("examelon.client-compose")
}

kotlin {
    android { namespace = "app.examelon.core.ads" }

    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
        }
    }
}
