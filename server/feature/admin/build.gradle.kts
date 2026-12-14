plugins {
    id("examelon.server-module")
}

dependencies {
    api(projects.server.domain)
    api(projects.server.platform)
    // Swagger UI for the admin dashboard's API docs, bundled so the pages load nothing from outside (the CSP forbids it).
    implementation(libs.swagger.ui)
    implementation(libs.slf4j.api)
}
