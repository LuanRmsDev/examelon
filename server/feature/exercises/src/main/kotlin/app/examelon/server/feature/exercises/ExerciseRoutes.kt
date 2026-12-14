package app.examelon.server.feature.exercises

import app.examelon.server.core.InvalidInput
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.limits.Metrics
import app.examelon.server.domain.limits.UsageService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Exercise sets (Grammar, Vocabulary, Reading): HTTP only. The rules are in [ExerciseService].
 * Everything needs a signed-in learner: the question bank is the product's content.
 *
 * - `GET  /exercises/{skill}/sets?topic=&level=&exam=&seed=&offset=&limit=`  a random page of published sets.
 * - `GET  /exercises/{skill}/facets`   topics, levels and exams that have sets, with counts.
 * - `GET  /exercises/sets/{id}`        a set with its items. **No answer keys or explanations.**
 * - `POST /exercises/sets/{id}/submit` every answer in, the score and the full review out. The attempt is saved.
 * - `GET  /exercises/history`          the learner's own attempts, newest first.
 */
fun Route.exerciseRoutes(service: ExerciseService, limits: RateLimits = RateLimits(), usage: UsageService? = null) {
    route("/exercises") {
        authenticate(SUPABASE_AUTH) {
            get("/history") { call.respond(withContext(Dispatchers.IO) { service.history(call.authUser.id) }) }

            get("/sets/{id}") {
                val id = call.parameters["id"].orEmpty()
                val user = call.authUser.id
                // Opening a set is the start of an exercise. Counted after the set was found, so a wrong id costs nothing.
                call.respond(withContext(Dispatchers.IO) { service.set(id).also { usage?.consume(user, Metrics.PRACTICE, "set:$id") } })
            }

            post("/sets/{id}/submit") {
                if (call.limited(limits.submits)) return@post
                val id = call.parameters["id"].orEmpty()
                val request = call.receive<ExerciseSubmit>()
                val user = call.authUser.id
                call.respond(withContext(Dispatchers.IO) { service.submit(user, id, request) })
            }

            get("/{skill}/facets") {
                val skill = ExerciseSkill.fromWire(call.parameters["skill"]) ?: throw InvalidInput("Unknown skill")
                call.respond(withContext(Dispatchers.IO) { service.facets(skill) })
            }

            get("/{skill}/sets") {
                val skill = ExerciseSkill.fromWire(call.parameters["skill"]) ?: throw InvalidInput("Unknown skill")
                val q = call.request.queryParameters
                call.respond(
                    withContext(Dispatchers.IO) {
                        service.sets(
                            skill, q["topic"]?.take(40), q["level"]?.take(2), q["exam"]?.take(40),
                            q["seed"]?.toLongOrNull() ?: 0L, q["offset"]?.toIntOrNull() ?: 0, q["limit"]?.toIntOrNull() ?: 10,
                        )
                    },
                )
            }
        }
    }
}
