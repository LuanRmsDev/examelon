plugins {
    id("examelon.server-module")
}

dependencies {
    api(projects.server.domain)
    api(libs.hikari)
    implementation(libs.postgresql)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    // R2 speaks the S3 API. The URL-connection client keeps the AWS SDK from pulling in Apache and Netty HTTP clients.
    implementation(libs.aws.s3) { exclude(group = "software.amazon.awssdk", module = "apache-client"); exclude(group = "software.amazon.awssdk", module = "netty-nio-client") }
    implementation(libs.aws.url.connection.client)
    implementation(libs.slf4j.api)
}
