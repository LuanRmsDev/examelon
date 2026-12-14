plugins {
    `kotlin-dsl`
}

kotlin {
    jvmToolchain(17)
}

// The Gradle plugins the convention plugins apply. Their versions come from gradle/libs.versions.toml, like the rest.
dependencies {
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    implementation("org.jetbrains.kotlin:kotlin-serialization:${libs.versions.kotlin.get()}")
    implementation("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${libs.versions.kotlin.get()}")
    implementation("org.jetbrains.compose:compose-gradle-plugin:${libs.versions.compose.multiplatform.get()}")
    implementation("io.ktor.plugin:plugin:${libs.versions.ktor.get()}")
    implementation("com.android.tools.build:gradle:${libs.versions.agp.get()}")
}
