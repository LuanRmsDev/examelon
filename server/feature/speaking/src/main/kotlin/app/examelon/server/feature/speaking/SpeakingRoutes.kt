package app.examelon.server.feature.speaking

import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.limits.practice
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

/**
 * Speaking practice: HTTP only. The rules are in [SpeakingService]. Everything needs a signed-in learner.
 *
 * - `GET    /speaking/prompts?task=&limit=&offset=&seed=` a batch of published prompts in a random order (`task` is one of the `SpeakingTask` wire names);
 *                                                        the answer carries the `seed` and `nextOffset` to continue the same order.
 * - `POST   /speaking/prompts/{id}/attempt`          a 16 kHz mono WAV in (up to two minutes), the feedback out. The recording is not kept.
 * - `GET    /speaking/attempts`                      the learner's own history, newest first.
 * - `GET    /speaking/attempts/{id}`                 one of their own attempts, with its full feedback.
 * - `DELETE /speaking/attempts/{id}`                 erases one of their own attempts.
 */
fun Route.speakingRoutes(service: SpeakingService, limits: RateLimits = RateLimits(), usage: UsageService? = null) {
    route("/speaking") {
        authenticate(SUPABASE_AUTH) {
            get("/prompts") {
                if (call.limited(limits.checks)) return@get
                val q = call.request.queryParameters
                call.response.header("Cache-Control", "private, no-store")
                call.respond(service.prompts(q["task"], q["limit"]?.toIntOrNull() ?: 20, q["offset"]?.toIntOrNull() ?: 0, q["seed"]?.toLongOrNull() ?: kotlin.random.Random.nextLong()))
            }

            post("/prompts/{id}/attempt") {
                if (call.limited(limits.speakingAttempts)) return@post
                // Never read more than the limit, whatever the proxy lets through: one byte over is enough to refuse.
                val wav = call.receiveChannel().readRemaining(SpeakingService.MAX_WAV_BYTES + 1L).readByteArray()
                // One recorded answer is one counted exercise; the count is given back when the recording is refused or scoring fails.
                call.respond(usage.practice(call.authUser.id) { service.attempt(call.authUser.id, call.parameters["id"].orEmpty(), wav) })
            }

            get("/attempts") {
                if (call.limited(limits.checks)) return@get
                call.response.header("Cache-Control", "private, no-store")
                call.respond(service.history(call.authUser.id))
            }

            get("/attempts/{id}") {
                if (call.limited(limits.checks)) return@get
                call.response.header("Cache-Control", "private, no-store")
                call.respond(service.feedback(call.authUser.id, call.parameters["id"].orEmpty()))
            }

            delete("/attempts/{id}") {
                if (call.limited(limits.checks)) return@delete
                service.deleteAttempt(call.authUser.id, call.parameters["id"].orEmpty())
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
