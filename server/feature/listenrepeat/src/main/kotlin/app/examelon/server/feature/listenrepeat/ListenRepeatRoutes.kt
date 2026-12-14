package app.examelon.server.feature.listenrepeat

import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.limits.practice
import app.examelon.server.domain.listenrepeat.ClipAudio
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SUPABASE_AUTH
import app.examelon.server.platform.authUser
import app.examelon.server.platform.limited
import io.ktor.http.ContentType
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

/**
 * Listen & repeat: HTTP only. The rules are in [ListenRepeatService].
 *
 * - `GET  /filters`          the accents and lengths available, with clip counts.
 * - `GET  /clips`            the clip order for a session (ids and durations only, no transcripts).
 *                            Optional repeated `accent=` and `length=short|medium|long` narrow it down. Served in small batches:
 *                            `limit` (default 10, at most 50), `offset` and `seed`. The first call omits `seed` and the answer
 *                            carries one; later calls send it back with `offset = nextOffset` to continue the same random order.
 * - `GET  /clips/{id}/audio` redirects to the audio on the CDN (served from the classpath when no CDN is configured).
 *                            The summaries carry `audioUrl`, so apps normally skip this. Public: `<audio>` cannot send a token.
 * - `POST /clips/{id}/attempt` a WAV recording (16 kHz mono) in, the score out. Requires sign-in.
 */
fun Route.listenRepeatRoutes(service: ListenRepeatService, limits: RateLimits = RateLimits(), usage: UsageService? = null) {
    route("/listen-repeat") {
        get("/filters") {
            // Rarely changes: let apps and the CDN keep it for a few minutes.
            call.response.header("Cache-Control", "public, max-age=300")
            call.respond(service.filterOptions)
        }

        get("/clips") {
            val q = call.request.queryParameters
            call.respond(
                service.clips(
                    accents = q.getAll("accent").orEmpty().toSet(),
                    lengthNames = q.getAll("length").orEmpty(),
                    seed = q["seed"]?.toLongOrNull() ?: kotlin.random.Random.nextLong(),
                    offset = q["offset"]?.toIntOrNull() ?: 0,
                    limit = q["limit"]?.toIntOrNull() ?: ClipCatalog.DEFAULT_PAGE,
                ),
            )
        }

        get("/clips/{id}/audio") {
            when (val audio = service.audio(call.parameters["id"].orEmpty())) {
                is ClipAudio.Redirect -> call.respondRedirect(audio.url)
                is ClipAudio.Bytes -> {
                    call.response.header("Cache-Control", "public, max-age=86400")
                    call.respondBytes(audio.bytes, ContentType.Audio.MPEG)
                }
            }
        }

        authenticate(SUPABASE_AUTH) {
            post("/clips/{id}/attempt") {
                if (call.limited(limits.attempts)) return@post
                // Never read more than the limit, whatever the proxy lets through: one byte over is enough to refuse.
                val wav = call.receiveChannel().readRemaining(ListenRepeatService.MAX_WAV_BYTES + 1L).readByteArray()
                // One recorded attempt is one counted exercise; the count is given back when the recording is refused or scoring fails.
                call.respond(usage.practice(call.authUser.id) { service.attempt(call.parameters["id"].orEmpty(), wav) })
            }
        }
    }
}
