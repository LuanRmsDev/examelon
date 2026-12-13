package app.examelon.server.plan

import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.authUser
import app.examelon.server.auth.limited
import io.ktor.server.auth.authenticate
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * `GET /me/plan`: the signed-in learner's plan and what it allows. The user id comes from the verified token, never from the request.
 */
fun Route.planRoutes(service: PlanService, limits: RateLimits = RateLimits()) {
    authenticate(SUPABASE_AUTH) {
        get("/me/plan") {
            if (call.limited(limits.checks)) return@get
            call.response.header("Cache-Control", "private, no-store")
            call.respond(service.planOf(call.authUser.id))
        }
    }
}
