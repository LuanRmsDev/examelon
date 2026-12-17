package app.examelon.server.domain.speaking

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.server.core.Unavailable
import app.examelon.server.core.UpstreamFailure
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.listenrepeat.TranscriptionException
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingHistory
import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask
import app.examelon.shared.api.SpeechStats
import app.examelon.shared.scoring.SpeakingScoring
import java.time.Clock
import java.util.UUID
import java.util.concurrent.Semaphore
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The rules of Speaking practice: which prompts a learner gets, what a recording must look like, how it is scored and
 * what is kept. **The recording is never kept**: it is analysed in memory and dropped; only the transcript and the
 * scores are stored. No HTTP in here (the routes translate).
 */
class SpeakingService(
    private val repository: SpeakingRepository,
    /** Null when speech recognition is not configured: attempts then answer "unavailable". */
    private val transcriber: Transcriber?,
    /** Shared with Listen & repeat: each analysis is a whole Whisper process. */
    private val scoringSlots: Semaphore,
    private val clock: Clock = Clock.systemUTC(),
    private val newId: () -> String = { UUID.randomUUID().toString() },
    /** Off for now (a product decision): no transcript, score or feedback of a learner is stored. */
    private val recordAttempts: Boolean = false,
) {
    /**
     * One batch of the published prompts in a random order that [seed] fixes, so a learner does not meet the same
     * prompts first every time. Ask again with the same seed and `offset = nextOffset` to continue that order.
     */
    suspend fun prompts(taskName: String?, limit: Int, offset: Int, seed: Long): SpeakingPromptList {
        val task = taskName?.takeIf { it.isNotBlank() }?.let { SpeakingTask.fromWire(it) ?: throw InvalidInput("Unknown task") }
        val size = limit.coerceIn(1, MAX_PAGE)
        val start = offset.coerceAtLeast(0)
        return withContext(Dispatchers.IO) {
            val order = repository.publishedIds(task).shuffled(Random(seed))
            val ids = order.drop(start).take(size)
            val byId = repository.publishedByIds(ids).associateBy { it.id }
            val next = (start + size).takeIf { it < order.size }
            SpeakingPromptList(ids.mapNotNull { byId[it] }.map(::toDto), order.size, seed, next)
        }
    }

    /** Every published prompt of [task] written for [exam] (named in its `exams`): a mock test draws its questions from these. */
    suspend fun examPrompts(task: SpeakingTask, exam: String): List<SpeakingPrompt> = withContext(Dispatchers.IO) {
        repository.publishedByIds(repository.publishedIds(task)).filter { exam in it.exams }.map(::toDto)
    }

    /** The published prompts with these ids, whatever their number (a mock test looks up the prompts it has already chosen). */
    suspend fun promptsByIds(ids: Collection<String>): List<SpeakingPrompt> =
        if (ids.isEmpty()) emptyList() else withContext(Dispatchers.IO) { repository.publishedByIds(ids.distinct()).map(::toDto) }

    suspend fun attempt(userId: String, promptId: String, wav: ByteArray): SpeakingFeedback {
        val prompt = withContext(Dispatchers.IO) { published(promptId) } ?: throw NotFound("Unknown prompt")
        return score(userId, prompt, wav)
    }

    /**
     * A mock test's speaking question: a published prompt answered for [responseSeconds] (an exam may give longer than practice
     * does), or with [promptId] null, a task with no stored prompt (describe a photo), scored as a free answer of that length.
     * Nothing is stored, whatever [recordAttempts] says: the mock test keeps its own review.
     */
    suspend fun examAttempt(promptId: String?, task: SpeakingTask, responseSeconds: Int, wav: ByteArray, answers: List<String> = emptyList()): SpeakingFeedback {
        val stored = promptId?.let { withContext(Dispatchers.IO) { published(it) } ?: throw NotFound("Unknown prompt") }
        val prompt = stored?.let { StoredPrompt(it.id, it.task, it.title, it.text, it.level, it.exams, it.prepSeconds, responseSeconds, it.status, it.answers) }
            ?: StoredPrompt(EXAM_PROMPT, task, "", "", "B1", emptyList(), 0, responseSeconds, "published", answers)
        return score(null, prompt, wav)
    }

    private suspend fun score(userId: String?, prompt: StoredPrompt, wav: ByteArray): SpeakingFeedback {
        val transcriber = transcriber
            ?: throw Unavailable("Speech recognition is not configured on this server (set WHISPER_MODEL).")
        if (wav.size !in MIN_WAV_BYTES..MAX_WAV_BYTES || !wav.isWav()) throw InvalidInput("Send a 16 kHz mono WAV recording of up to two minutes.")
        val audio = WavAudio.parse(wav)?.trimmed() ?: throw InvalidInput("Send a 16 kHz mono WAV recording of up to two minutes.")
        if (audio.samples.isEmpty()) throw InvalidInput(NOT_HEARD)
        val (pauseCount, longestPause) = audio.pauses()
        val stats = SpeechStats((audio.seconds * 1000).toInt(), pauseCount, longestPause)

        // On a one-CPU server, say "busy" rather than pile analyses up.
        if (!scoringSlots.tryAcquire()) throw Unavailable("We're busy analyzing other recordings. Try again in a few seconds.", retryAfterSeconds = 5)
        val heard = try {
            withContext(Dispatchers.IO) { transcriber.transcribe(wav) }
        } catch (e: TranscriptionException) {
            throw UpstreamFailure("Could not analyze your recording. Try again.").apply { initCause(e) }
        } finally {
            scoringSlots.release()
        }

        val score = when (prompt.task) {
            SpeakingTask.READ_ALOUD -> SpeakingScoring.scoreReadAloud(prompt.text, heard, stats)
            SpeakingTask.SPEAK_TOPIC, SpeakingTask.INTERVIEW, SpeakingTask.CUE_CARD, SpeakingTask.SITUATION ->
                SpeakingScoring.scoreTopic(heard, stats, prompt.responseSeconds)
            SpeakingTask.SHORT_ANSWER, SpeakingTask.OPPOSITE -> SpeakingScoring.scoreAnswer(prompt.answers, heard, stats)
            SpeakingTask.SENTENCE_BUILD -> SpeakingScoring.scoreSentenceBuild(prompt.answers, heard, stats)
            SpeakingTask.RETELL -> SpeakingScoring.scoreRetell(prompt.answers, heard, stats)
        }
        // Too little speech to judge: nothing is scored and nothing is stored.
        if (!score.enoughSpeech) throw InvalidInput(NOT_HEARD)
        val feedback = SpeakingFeedback(
            attemptId = newId(),
            promptId = prompt.id,
            task = prompt.task,
            transcript = heard,
            overall = score.overall,
            // A right/wrong drill has no CEFR estimate: it carries the prompt's own level, which the app does not show.
            level = if (score.correct != null) prompt.level else score.level,
            criteria = score.criteria,
            stats = stats,
            wordCount = score.wordCount,
            wordsPerMinute = score.wordsPerMinute,
            words = score.words,
            extraWords = score.extraWords,
            limits = if (score.correct != null) DRILL_LIMITS else LIMITS,
            correct = score.correct,
            answerKey = score.answerKey,
        )
        if (recordAttempts && userId != null) withContext(Dispatchers.IO) { repository.saveAttempt(userId, feedback, clock.instant()) }
        return feedback
    }

    suspend fun history(userId: String): SpeakingHistory = withContext(Dispatchers.IO) {
        SpeakingHistory(
            repository.attempts(userId, HISTORY_LIMIT).map {
                SpeakingAttemptSummary(it.id, it.promptId, it.task, it.title, it.overall, it.level, it.transcript, it.createdAt.toString())
            },
        )
    }

    /** One of the learner's own attempts. Someone else's id is "not found", the same as an id that does not exist. */
    suspend fun feedback(userId: String, attemptId: String): SpeakingFeedback =
        withContext(Dispatchers.IO) { repository.feedback(userId, attemptId) } ?: throw NotFound("Unknown attempt")

    suspend fun deleteAttempt(userId: String, attemptId: String) {
        if (!withContext(Dispatchers.IO) { repository.deleteAttempt(userId, attemptId) }) throw NotFound("Unknown attempt")
    }

    private fun published(id: String): StoredPrompt? =
        if (!SpeakingContent.ID.matches(id)) null else repository.prompt(id)?.takeIf { it.status == "published" }

    private fun toDto(p: StoredPrompt) = SpeakingPrompt(p.id, p.task, p.title, p.text, p.level, p.exams, p.prepSeconds, p.responseSeconds)

    companion object {
        /** Two minutes of 16 kHz 16-bit mono audio is 3.84 MB. */
        const val MAX_WAV_BYTES = 4_000_000
        /** The id a mock test's prompt-less speaking question is scored under: never a stored prompt's (those match [SpeakingContent.ID]). */
        const val EXAM_PROMPT = "exam:free"
        const val MIN_WAV_BYTES = 1_000
        const val MAX_PAGE = 50
        const val HISTORY_LIMIT = 100
        const val NOT_HEARD = "We could not hear enough speech to give feedback. Check your microphone and try again."
        val DRILL_LIMITS = listOf(
            "The answer is checked against a list of accepted answers. A correct answer worded in a way we did not list may be marked wrong.",
            "Scores are estimates, not an exam score.",
        )
        val LIMITS = listOf(
            "This feedback measures speed, pauses, word variety and amount said. It does not check grammar or how well you answered the topic yet.",
            "Scores are estimates, not an exam score.",
        )
    }
}

private fun ByteArray.isWav() =
    size > 12 && decodeToString(0, 4) == "RIFF" && decodeToString(8, 12) == "WAVE"
