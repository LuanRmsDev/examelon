plugins {
    id("examelon.server-module")
}

dependencies {
    api(projects.server.core)
    api(libs.ktor.server.core)
    api(libs.ktor.server.auth)
    api(libs.ktor.server.auth.jwt)
    api(libs.ktor.server.call.id)
    api(libs.ktor.server.content.negotiation)
    api(libs.ktor.server.status.pages)
    api(libs.kotlinx.serialization.json)
}
