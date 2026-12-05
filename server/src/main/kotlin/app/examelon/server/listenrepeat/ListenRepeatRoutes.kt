package app.examelon.server.listenrepeat

import app.examelon.server.auth.RateLimits
import app.examelon.server.auth.SUPABASE_AUTH
import app.examelon.server.auth.limited
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.scoring.RepeatScoring
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondBytes
import io.ktor.server.response.header
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable

@Serializable
data class ApiError(val error: String)

/** Longest recording we accept: 10 s of 16 kHz 16-bit mono audio is 320 KB. */
private const val MAX_WAV_BYTES = 1_000_000
private const val MIN_WAV_BYTES = 1_000

/**
 * Listen & repeat.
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
fun Route.listenRepeatRoutes(catalog: ClipCatalog, transcriber: Transcriber?, limits: RateLimits = RateLimits()) {
    route("/listen-repeat") {
        get("/filters") {
            // Rarely changes: let apps and the CDN keep it for a few minutes.
            call.response.header("Cache-Control", "public, max-age=300")
            call.respond(catalog.filterOptions)
        }

        get("/clips") {
            val accents = call.request.queryParameters.getAll("accent").orEmpty().toSet()
            val lengths = call.request.queryParameters.getAll("length").orEmpty()
                .map { name -> ClipLength.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    ?: return@get call.respond(HttpStatusCode.BadRequest, ApiError("Unknown length '$name'")) }
                .toSet()
            val q = call.request.queryParameters
            val limit = (q["limit"]?.toIntOrNull() ?: ClipCatalog.DEFAULT_PAGE).coerceIn(1, ClipCatalog.MAX_PAGE)
            val offset = (q["offset"]?.toIntOrNull() ?: 0).coerceAtLeast(0)
            val seed = q["seed"]?.toLongOrNull() ?: kotlin.random.Random.nextLong()
            call.respond(catalog.page(accents, lengths, seed, offset, limit))
        }

        get("/clips/{id}/audio") {
            catalog.audioUrl(call.parameters["id"].orEmpty())?.let { return@get call.respondRedirect(it) }
            val bytes = catalog.audio(call.parameters["id"].orEmpty())
                ?: return@get call.respond(HttpStatusCode.NotFound, ApiError("Unknown clip"))
            call.response.header("Cache-Control", "public, max-age=86400")
            call.respondBytes(bytes, ContentType.Audio.MPEG)
        }

        authenticate(SUPABASE_AUTH) {
            post("/clips/{id}/attempt") {
                if (call.limited(limits.attempts)) return@post
                val clip = catalog[call.parameters["id"].orEmpty()]
                    ?: return@post call.respond(HttpStatusCode.NotFound, ApiError("Unknown clip"))
                if (transcriber == null) {
                    return@post call.respond(
                        HttpStatusCode.ServiceUnavailable,
                        ApiError("Speech recognition is not configured on this server (set WHISPER_MODEL)."),
                    )
                }
                // Never read more than the limit, whatever the proxy lets through: one byte over is enough to refuse.
                val wav = call.receiveChannel().readRemaining(MAX_WAV_BYTES + 1L).readByteArray()
                if (wav.size !in MIN_WAV_BYTES..MAX_WAV_BYTES || !wav.isWav()) {
                    return@post call.respond(HttpStatusCode.BadRequest, ApiError("Send a short 16 kHz mono WAV recording."))
                }
                // Each analysis is a whole Whisper process on a one-CPU server: when it is busy, say so rather than pile up.
                if (!limits.scoringSlots.tryAcquire()) {
                    call.response.header("Retry-After", "5")
                    return@post call.respond(HttpStatusCode.ServiceUnavailable, ApiError("We're busy analyzing other recordings. Try again in a few seconds."))
                }
                val heard = try {
                    withContext(Dispatchers.IO) { transcriber.transcribe(wav) }
                } catch (e: TranscriptionException) {
                    call.application.environment.log.error("Transcription failed", e)
                    return@post call.respond(HttpStatusCode.BadGateway, ApiError("Could not analyze your recording. Try again."))
                } finally {
                    limits.scoringSlots.release()
                }
                val result = RepeatScoring.score(clip.text, heard)
                call.respond(
                    AttemptResponse(
                        clipId = clip.id,
                        referenceText = clip.text,
                        transcript = heard,
                        score = result.score,
                        rating = result.rating,
                        words = result.words,
                        extraWords = result.extraWords,
                        accent = clip.accent,
                    ),
                )
            }
        }
    }
}

private fun ByteArray.isWav() =
    size > 12 && decodeToString(0, 4) == "RIFF" && decodeToString(8, 12) == "WAVE"
