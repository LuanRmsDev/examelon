plugins {
    id("examelon.server-module")
}

dependencies {
    // The rules know nothing of HTTP, SQL or S3: there is no Ktor, JDBC or AWS here, so none of them can be imported.
    api(projects.server.core)
    api(projects.shared)
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.slf4j.api)
}
