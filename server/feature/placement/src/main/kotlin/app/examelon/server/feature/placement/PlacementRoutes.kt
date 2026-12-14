package app.examelon.server.feature.placement

import app.examelon.server.core.InvalidInput
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.domain.placement.PlacementService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import app.examelon.shared.api.PlacementSubmit
import io.ktor.http.HttpHeaders
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

/**
 * - `POST /placement/start`        builds the test (no answer keys), counts it as the day's test and remembers what it asked.
 * - `POST /placement/{id}/speaking/{index}`  the WAV recording (16 kHz mono) of one speaking question. Kept with the test, not scored aloud.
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
            post("/{id}/speaking/{index}") {
                // Scoring a recording costs CPU, so it has the attempts limit; never read more than the recording limit.
                if (call.limited(limits.attempts)) return@post
                val id = call.parameters["id"].orEmpty()
                val index = call.parameters["index"]?.toIntOrNull() ?: throw InvalidInput("Unknown speaking question")
                val wav = call.receiveChannel().readRemaining(ListenRepeatService.MAX_WAV_BYTES + 1L).readByteArray()
                val user = call.authUser.id
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(service.speak(user, id, index, wav))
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
