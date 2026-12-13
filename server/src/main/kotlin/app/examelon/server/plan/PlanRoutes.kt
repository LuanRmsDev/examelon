package app.examelon.server.plan

import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.authUser
import app.examelon.server.auth.limited
import app.examelon.server.limits.UsageService
import app.examelon.server.results.ResultsService
import io.ktor.server.auth.authenticate
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * `GET /me/plan`: the signed-in learner's plan, what it allows and, for a free learner, what has been used today. The user id comes from the verified token, never from the request.
 */
fun Route.planRoutes(service: PlanService, limits: RateLimits = RateLimits(), usage: UsageService? = null, results: ResultsService? = null) {
    authenticate(SUPABASE_AUTH) {
        get("/me/plan") {
            if (call.limited(limits.checks)) return@get
            call.response.header("Cache-Control", "private, no-store")
            val user = call.authUser.id
            call.respond(withContext(Dispatchers.IO) { service.planOf(user).copy(usage = usage?.usageOf(user), placementsTaken = results?.placementsTaken(user) ?: 0) })
        }
    }
}
