package app.examelon.server.listenrepeat

import app.examelon.server.platform.InvalidInput
import app.examelon.server.platform.NotFound
import app.examelon.server.platform.Unavailable
import app.examelon.server.platform.UpstreamFailure
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.scoring.RepeatScoring
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Semaphore

/** Where a clip's audio is: on the CDN, or here in the server's own files. */
sealed interface ClipAudio {
    data class Redirect(val url: String) : ClipAudio
    class Bytes(val bytes: ByteArray) : ClipAudio
}

/**
 * The rules of Listen & repeat: which clips a session gets, what a recording must look like, how it is scored.
 * No HTTP in here (the routes translate). Errors are domain exceptions.
 */
class ListenRepeatService(
    private val catalog: ClipCatalog,
    /** Null when speech recognition is not configured: attempts then answer "unavailable". */
    private val transcriber: Transcriber?,
    /** How many recordings are analysed at once. Each is a whole Whisper process. */
    private val scoringSlots: Semaphore,
) {
    val filterOptions: FilterOptions get() = catalog.filterOptions

    /** Whether a recording can be scored here (a speech recognizer is set up). */
    val canListen: Boolean get() = transcriber != null

    /** One batch of the clip order. [lengthNames] are matched ignoring case; an unknown one is refused. */
    fun clips(accents: Set<String>, lengthNames: List<String>, seed: Long, offset: Int, limit: Int): ClipListResponse {
        val lengths = lengthNames.map { name ->
            ClipLength.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: throw InvalidInput("Unknown length '$name'")
        }.toSet()
        return catalog.page(accents, lengths, seed, offset.coerceAtLeast(0), limit.coerceIn(1, ClipCatalog.MAX_PAGE))
    }

    fun audio(clipId: String): ClipAudio {
        catalog.audioUrl(clipId)?.let { return ClipAudio.Redirect(it) }
        return ClipAudio.Bytes(catalog.audio(clipId) ?: throw NotFound("Unknown clip"))
    }

    /** Scores a recording against the clip's text. Checks the clip and the server first, so a refused call costs nothing. */
    suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse {
        val clip = catalog[clipId] ?: throw NotFound("Unknown clip")
        val transcriber = transcriber
            ?: throw Unavailable("Speech recognition is not configured on this server (set WHISPER_MODEL).")
        if (wav.size !in MIN_WAV_BYTES..MAX_WAV_BYTES || !wav.isWav()) throw InvalidInput("Send a short 16 kHz mono WAV recording.")
        // On a one-CPU server, say "busy" rather than pile analyses up.
        if (!scoringSlots.tryAcquire()) throw Unavailable("We're busy analyzing other recordings. Try again in a few seconds.", retryAfterSeconds = 5)
        val heard = try {
            withContext(Dispatchers.IO) { transcriber.transcribe(wav) }
        } catch (e: TranscriptionException) {
            throw UpstreamFailure("Could not analyze your recording. Try again.").apply { initCause(e) }
        } finally {
            scoringSlots.release()
        }
        val result = RepeatScoring.score(clip.text, heard)
        return AttemptResponse(
            clipId = clip.id,
            referenceText = clip.text,
            transcript = heard,
            score = result.score,
            rating = result.rating,
            words = result.words,
            extraWords = result.extraWords,
            accent = clip.accent,
        )
    }

    companion object {
        /** Longest recording we accept: 10 s of 16 kHz 16-bit mono audio is 320 KB. */
        const val MAX_WAV_BYTES = 1_000_000
        const val MIN_WAV_BYTES = 1_000
    }
}

private fun ByteArray.isWav() =
    size > 12 && decodeToString(0, 4) == "RIFF" && decodeToString(8, 12) == "WAVE"
