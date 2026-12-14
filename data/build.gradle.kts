plugins {
    id("examelon.client-module")
}

// The implementations of the domain's interfaces: the Examelon API over HTTP and Supabase for sign-in.
kotlin {
    android { namespace = "app.examelon.data" }

    sourceSets {
        commonMain.dependencies {
            api(projects.domain)
            implementation(project.dependencies.platform(libs.supabase.bom))
            implementation(libs.supabase.auth)
            implementation(libs.supabase.postgrest)
        }
    }
}
