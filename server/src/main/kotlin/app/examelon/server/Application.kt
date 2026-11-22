package app.examelon.server

import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.SupabaseAuthConfig
import app.examelon.server.auth.authUser
import app.examelon.server.auth.supabaseJwt
import app.examelon.shared.api.HealthResponse
import app.examelon.shared.api.MeResponse
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.listenrepeat.Transcriber
import app.examelon.server.listenrepeat.WhisperCliTranscriber
import app.examelon.server.listenrepeat.listenRepeatRoutes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.authenticate
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    val auth = SupabaseAuthConfig.fromEnv()
    val transcriber = WhisperCliTranscriber.fromEnv()
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = { module(auth, transcriber = transcriber) })
        .start(wait = true)
}

fun Application.module(
    auth: SupabaseAuthConfig,
    clips: ClipCatalog = ClipCatalog.fromResources(),
    transcriber: Transcriber? = null,
) {
    install(ContentNegotiation) { json() }
    install(CORS) {
        // The web app runs on another origin during development (localhost:3000 -> localhost:8080).
        // Native apps are not subject to CORS. Set CORS_ORIGINS="https://app.example.com,..." for deployments.
        val origins = System.getenv("CORS_ORIGINS")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        if (origins.isNullOrEmpty()) {
            allowOrigins { it.startsWith("http://localhost:") || it.startsWith("http://127.0.0.1:") }
        } else {
            origins.forEach { allowHost(it.substringAfter("://"), schemes = listOf(it.substringBefore("://"))) }
        }
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Post)
    }
    install(Authentication) { supabaseJwt(auth) }
    routing {
        get("/health") {
            call.respond(HealthResponse(status = "ok", version = "0.1.0"))
        }
        route("/v1") {
            listenRepeatRoutes(clips, transcriber)
            authenticate(SUPABASE_AUTH) {
                get("/me") {
                    val user = call.authUser
                    call.respond(MeResponse(id = user.id, email = user.email))
                }
            }
        }
    }
}
