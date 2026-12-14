package app.examelon.server.feature.listening

import app.examelon.server.domain.limits.Metrics
import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.listening.ListeningService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import app.examelon.shared.api.CheckRequest
import app.examelon.shared.api.SubmitRequest
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Listening practice tests: HTTP only. The rules are in [ListeningService].
 *
 * Everything needs a signed-in learner: the question bank is the product's content, so it is not served to visitors.
 *
 * - `GET  /listening/tests?exam=`        the published tests; `exam` (repeatable) narrows them to those exam codes.
 * - `GET  /listening/tests/{id}`         a test with its parts and questions. **No answer keys, explanations or transcripts.**
 * - `POST /listening/questions/{id}/check` the answer to one question in, the review out: practice mode feedback.
 * - `POST /listening/tests/{id}/submit`  every answer in, the score and the full review out. The attempt is saved.
 */
fun Route.listeningRoutes(service: ListeningService, limits: RateLimits = RateLimits(), usage: UsageService? = null) {
    route("/listening") {
        authenticate(SUPABASE_AUTH) {
            get("/tests") {
                call.response.header("Cache-Control", "private, max-age=300")
                val exams = call.request.queryParameters.getAll("exam").orEmpty()
                call.respond(withContext(Dispatchers.IO) { service.tests(exams) })
            }

            get("/tests/{id}") {
                val id = call.parameters["id"].orEmpty()
                val user = call.authUser.id
                // Opening a test is the start of an exercise. Counted after the test was found, so a wrong id costs nothing.
                call.respond(withContext(Dispatchers.IO) { service.test(id).also { usage?.consume(user, Metrics.PRACTICE, "listening:$id") } })
            }

            post("/questions/{id}/check") {
                if (call.limited(limits.checks)) return@post
                val id = call.parameters["id"].orEmpty()
                val answer = call.receive<CheckRequest>().answer
                call.respond(withContext(Dispatchers.IO) { service.check(id, answer) })
            }

            post("/tests/{id}/submit") {
                if (call.limited(limits.submits)) return@post
                val id = call.parameters["id"].orEmpty()
                val request = call.receive<SubmitRequest>()
                val user = call.authUser.id
                call.respond(withContext(Dispatchers.IO) { service.submit(user, id, request) })
            }
        }
    }
}
