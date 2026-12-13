package app.examelon.server.placement

import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.authUser
import app.examelon.server.auth.limited
import app.examelon.shared.api.PlacementSubmit
import io.ktor.http.HttpHeaders
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * - `POST /placement/start`        builds the test (no answer keys), counts it as the day's test and remembers what it asked.
 * - `POST /placement/{id}/submit`  every answer in, the level out. Works once per test, for the learner who started it.
 *
 * The user id comes from the verified token. Anything that builds or scores a test is rate limited.
 */
fun Route.placementRoutes(service: PlacementService, limits: RateLimits = RateLimits()) {
    route("/placement") {
        authenticate(SUPABASE_AUTH) {
            post("/start") {
                if (call.limited(limits.submits)) return@post
                val user = call.authUser.id
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(withContext(Dispatchers.IO) { service.start(user) })
            }
            post("/{id}/submit") {
                if (call.limited(limits.submits)) return@post
                val id = call.parameters["id"].orEmpty()
                val request = call.receive<PlacementSubmit>()
                val user = call.authUser.id
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(withContext(Dispatchers.IO) { service.submit(user, id, request) })
            }
        }
    }
}
