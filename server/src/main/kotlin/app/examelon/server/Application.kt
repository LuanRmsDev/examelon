package app.examelon.server

import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.SupabaseAuthConfig
import app.examelon.server.auth.authUser
import app.examelon.server.auth.supabaseJwt
import app.examelon.shared.api.HealthResponse
import app.examelon.shared.api.MeResponse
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
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = { module(auth) })
        .start(wait = true)
}

fun Application.module(auth: SupabaseAuthConfig) {
    install(ContentNegotiation) { json() }
    install(Authentication) { supabaseJwt(auth) }
    routing {
        get("/health") {
            call.respond(HealthResponse(status = "ok", version = "0.1.0"))
        }
        route("/v1") {
            authenticate(SUPABASE_AUTH) {
                get("/me") {
                    val user = call.authUser
                    call.respond(MeResponse(id = user.id, email = user.email))
                }
            }
        }
    }
}
