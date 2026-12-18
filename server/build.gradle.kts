plugins {
    id("examelon.server-app")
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
    // The composition root: the only module that sees both the features and the data behind them.
    implementation(projects.shared)
    implementation(projects.server.core)
    implementation(projects.server.platform)
    implementation(projects.server.domain)
    implementation(projects.server.data)
    implementation(projects.server.feature.admin)
    implementation(projects.server.feature.billing)
    implementation(projects.server.feature.exercises)
    implementation(projects.server.feature.listening)
    implementation(projects.server.feature.listenrepeat)
    implementation(projects.server.feature.mock)
    implementation(projects.server.feature.placement)
    implementation(projects.server.feature.plan)
    implementation(projects.server.feature.profile)
    implementation(projects.server.feature.results)
    implementation(projects.server.feature.speaking)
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
    implementation(libs.flyway.core)
    implementation(libs.aws.s3) { exclude(group = "software.amazon.awssdk", module = "apache-client"); exclude(group = "software.amazon.awssdk", module = "netty-nio-client") }

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.h2)
}

// The content tests read ../content and ../exams: declare them, or a content change alone leaves the last (cached) result in place.
tasks.withType<Test>().configureEach {
    inputs.dir(rootProject.file("content")).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("content")
    inputs.dir(rootProject.file("exams")).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("exams")
}

// Loads the bundled clips into R2 and the database from a dev machine. On a server use the jar directly (docs/engineering/environment-setup.md, "Load the catalog").
tasks.register<JavaExec>("migrateAudio") {
    group = "application"
    description = "Uploads the bundled listen & repeat audio to Cloudflare R2 and records the clips in the database"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.examelon.server.tools.MigrateAudioKt")
    if (project.hasProperty("dryRun")) args("--dry-run")
    // -Pdir=/path/to/folder loads that folder's clips.json and audio/ instead of the bundled 200
    project.findProperty("dir")?.let { args("--dir", it.toString()) }
}

// Loads a folder of listening content (listening.json + audio/) into R2 and the database. See tools/listening.
tasks.register<JavaExec>("loadListening") {
    group = "application"
    description = "Uploads listening recordings to Cloudflare R2 and records the tests in the database"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.examelon.server.tools.LoadListeningKt")
    if (project.hasProperty("dryRun")) args("--dry-run")
    if (project.hasProperty("noUpload")) args("--no-upload")
    project.findProperty("dir")?.let { args("--dir", it.toString()) }
}

// Development only: fills a local database from the files in git (exercises, speaking prompts, the bundled clips). See tools/LoadContent.kt.
tasks.register<JavaExec>("loadContent") {
    group = "application"
    description = "Loads exercise sets, speaking prompts and clips from git into the database named by DATABASE_URL (development)"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.examelon.server.tools.LoadContentKt")
    project.findProperty("exercises")?.let { args("--exercises", it.toString()) }
    project.findProperty("speaking")?.let { args("--speaking", it.toString()) }
    if (project.hasProperty("clips")) args("--clips")
    project.findProperty("audioTo")?.let { args("--audio-to", it.toString()) }
}
