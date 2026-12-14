plugins {
    id("examelon.server-module")
}

dependencies {
    // A feature sees the rules (domain) and the HTTP plumbing (platform), never the database or the bucket (data).
    api(projects.server.domain)
    api(projects.server.platform)
}
