plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
    application
}

group = "app.examelon"
version = "0.1.0"

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("app.examelon.server.ApplicationKt")
}

ktor {
    fatJar {
        archiveFileName.set("examelon-server.jar")
    }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.call.id)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.logback)
    implementation(libs.postgresql)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    // R2 speaks the S3 API. The URL-connection client keeps the AWS SDK from pulling in Apache and Netty HTTP clients.
    implementation(libs.aws.s3) { exclude(group = "software.amazon.awssdk", module = "apache-client"); exclude(group = "software.amazon.awssdk", module = "netty-nio-client") }
    implementation(libs.aws.url.connection.client)
    // Swagger UI for the admin dashboard's API docs, bundled so the pages load nothing from outside (the CSP forbids it).
    implementation(libs.swagger.ui)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.h2)
}

// Loads the bundled clips into R2 and the database from a dev machine. On a server use the jar directly (docs/engineering/environment-setup.md, "Load the catalog").
tasks.register<JavaExec>("migrateAudio") {
    group = "application"
    description = "Uploads the bundled listen & repeat audio to Cloudflare R2 and records the clips in the database"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.examelon.server.storage.MigrateAudioKt")
    if (project.hasProperty("dryRun")) args("--dry-run")
    // -Pdir=/path/to/folder loads that folder's clips.json and audio/ instead of the bundled 200
    project.findProperty("dir")?.let { args("--dir", it.toString()) }
}

// Loads a folder of listening content (listening.json + audio/) into R2 and the database. See tools/listening.
tasks.register<JavaExec>("loadListening") {
    group = "application"
    description = "Uploads listening recordings to Cloudflare R2 and records the tests in the database"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.examelon.server.storage.LoadListeningKt")
    if (project.hasProperty("dryRun")) args("--dry-run")
    project.findProperty("dir")?.let { args("--dir", it.toString()) }
}
