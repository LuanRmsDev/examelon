package app.examelon.server.feature.profile

import app.examelon.server.core.InvalidInput
import app.examelon.server.domain.profile.ProfileService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import app.examelon.shared.api.ProfileRequest
import io.ktor.http.HttpHeaders
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * `GET` and `PUT /me/profile`: the signed-in learner's answers about themselves. The id comes from the verified token, never
 * from the request. The answers are fixed codes, checked against the shared lists in the service.
 */
fun Route.profileRoutes(service: ProfileService, limits: RateLimits = RateLimits()) {
    authenticate(SUPABASE_AUTH) {
        get("/me/profile") {
            if (call.limited(limits.checks)) return@get
            val user = call.authUser.id
            call.response.header(HttpHeaders.CacheControl, "private, no-store")
            call.respond(withContext(Dispatchers.IO) { service.profileOf(user) })
        }
        put("/me/profile") {
            if (call.limited(limits.checks)) return@put
            val user = call.authUser.id
            val body = runCatching { call.receive<ProfileRequest>() }.getOrNull() ?: throw InvalidInput("Invalid request")
            call.response.header(HttpHeaders.CacheControl, "private, no-store")
            call.respond(withContext(Dispatchers.IO) { service.save(user, body) })
        }
    }
}
