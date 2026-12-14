package app.examelon.domain.speaking

import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask

/** Prompts asked for at a time. Small on purpose: the pool can be thousands, and every batch is a request the server pays for. */
const val BATCH_SIZE = 10

/** What the Speaking screens need from the server. A fake stands in for it in tests. */
interface SpeakingBackend {
    /**
     * One small batch of prompts from a random order. The first call (`seed` null) starts a new order and the answer
     * carries its seed; send that seed back with `offset = nextOffset` for the following batch.
     */
    suspend fun prompts(task: SpeakingTask, seed: Long? = null, offset: Int = 0, limit: Int = BATCH_SIZE): SpeakingPromptList

    /** Sends a WAV recording and returns the feedback. Throws `ApiException` with a readable message when it fails. */
    suspend fun attempt(promptId: String, wav: ByteArray): SpeakingFeedback
    suspend fun history(): List<SpeakingAttemptSummary>
    suspend fun deleteAttempt(id: String)
}
