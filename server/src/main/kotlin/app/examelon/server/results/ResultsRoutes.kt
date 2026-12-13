package app.examelon.server.results

import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.authUser
import app.examelon.server.auth.limited
import io.ktor.http.HttpHeaders
import io.ktor.server.auth.authenticate
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * `GET /me/progress`: the signed-in learner's current level, the history behind it and their test results. Only their own
 * (the id comes from the verified token), never cached.
 */
fun Route.resultsRoutes(service: ResultsService, limits: RateLimits = RateLimits()) {
    authenticate(SUPABASE_AUTH) {
        get("/me/progress") {
            if (call.limited(limits.checks)) return@get
            val user = call.authUser.id
            call.response.header(HttpHeaders.CacheControl, "private, no-store")
            call.respond(withContext(Dispatchers.IO) { service.progress(user) })
        }
    }
}
