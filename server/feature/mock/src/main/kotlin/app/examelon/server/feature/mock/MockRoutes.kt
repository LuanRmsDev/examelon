package app.examelon.server.feature.mock

import app.examelon.server.core.InvalidInput
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockSubmit
import io.ktor.http.HttpHeaders
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray

/**
 * - `GET  /mock/exams`                        the mock tests on offer, and what is missing for those that are not ready.
 * - `POST /mock/{exam}/start`                 starts a test (counts as the day's test); no questions yet.
 * - `POST /mock/{id}/sections/{n}/start`      hands out a section's questions and starts its clock; again while open, hands out the stage in progress.
 * - `POST /mock/{id}/sections/{n}/submit`     the answers of a stage; an adaptive section answers with its second stage.
 * - `POST /mock/{id}/sections/{n}/check`      marks one choice of a block marked as it goes (choosing replies in a conversation); the choice is then fixed.
 * - `POST /mock/{id}/speaking/{index}`        the WAV recording (16 kHz mono) of one speaking question, up to about two minutes.
 * - `POST /mock/{id}/finish`                  scores the test, sets the level, gives the result on the exam's scale. Once per test.
 *
 * The user id comes from the verified token and every test belongs to the learner who started it. Anything that builds or scores a
 * test is rate limited.
 */
fun Route.mockRoutes(service: MockTestService, limits: RateLimits = RateLimits()) {
    route("/mock") {
        authenticate(SUPABASE_AUTH) {
            get("/exams") {
                if (call.limited(limits.checks)) return@get
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(service.exams())
            }
            post("/{exam}/start") {
                if (call.limited(limits.submits)) return@post
                val user = call.authUser.id
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(service.start(user, call.parameters["exam"].orEmpty()))
            }
            post("/{id}/sections/{n}/start") {
                if (call.limited(limits.submits)) return@post
                val n = call.parameters["n"]?.toIntOrNull() ?: throw InvalidInput("Unknown section")
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(service.startSection(call.authUser.id, call.parameters["id"].orEmpty(), n))
            }
            post("/{id}/sections/{n}/submit") {
                if (call.limited(limits.submits)) return@post
                val n = call.parameters["n"]?.toIntOrNull() ?: throw InvalidInput("Unknown section")
                val request = call.receive<MockSubmit>()
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(service.submit(call.authUser.id, call.parameters["id"].orEmpty(), n, request))
            }
            post("/{id}/sections/{n}/check") {
                if (call.limited(limits.checks)) return@post
                val n = call.parameters["n"]?.toIntOrNull() ?: throw InvalidInput("Unknown section")
                val request = call.receive<MockCheck>()
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(withContext(Dispatchers.IO) { service.check(call.authUser.id, call.parameters["id"].orEmpty(), n, request) })
            }
            post("/{id}/speaking/{index}") {
                if (call.limited(limits.attempts)) return@post
                val index = call.parameters["index"]?.toIntOrNull() ?: throw InvalidInput("Unknown speaking question")
                val wav = call.receiveChannel().readRemaining(SpeakingService.MAX_WAV_BYTES + 1L).readByteArray()
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(service.speak(call.authUser.id, call.parameters["id"].orEmpty(), index, wav))
            }
            post("/{id}/finish") {
                if (call.limited(limits.submits)) return@post
                val user = call.authUser.id
                call.response.header(HttpHeaders.CacheControl, "private, no-store")
                call.respond(withContext(Dispatchers.IO) { service.finish(user, call.parameters["id"].orEmpty()) })
            }
        }
    }
}
