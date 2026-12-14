package app.examelon.server.feature.results

import app.examelon.server.domain.results.ResultsService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import io.ktor.http.HttpHeaders
import io.ktor.server.auth.authenticate
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * - `GET /me/progress`: the signed-in learner's current level, the history behind it and their test results.
 * - `GET /me/tests/{id}/review`: one of their finished tests, question by question.
 *
 * Only their own (the id comes from the verified token), never cached.
 */
fun Route.resultsRoutes(service: ResultsService, limits: RateLimits = RateLimits()) {
    authenticate(SUPABASE_AUTH) {
        get("/me/progress") {
            if (call.limited(limits.checks)) return@get
            val user = call.authUser.id
            call.response.header(HttpHeaders.CacheControl, "private, no-store")
            call.respond(withContext(Dispatchers.IO) { service.progress(user) })
        }
        get("/me/tests/{id}/review") {
            if (call.limited(limits.checks)) return@get
            val user = call.authUser.id
            val id = call.parameters["id"].orEmpty()
            call.response.header(HttpHeaders.CacheControl, "private, no-store")
            call.respond(withContext(Dispatchers.IO) { service.review(user, id.take(64)) })
        }
    }
}
