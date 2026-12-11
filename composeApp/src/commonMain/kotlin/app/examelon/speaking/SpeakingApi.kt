package app.examelon.speaking

import app.examelon.core.ApiClient
import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingHistory
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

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

class SpeakingApi(private val api: ApiClient) : SpeakingBackend {
    override suspend fun prompts(task: SpeakingTask, seed: Long?, offset: Int, limit: Int): SpeakingPromptList =
        api.get("/v1/speaking/prompts") {
            parameter("task", task.wire)
            parameter("limit", limit)
            parameter("offset", offset)
            seed?.let { parameter("seed", it) }
        }.body()

    override suspend fun attempt(promptId: String, wav: ByteArray): SpeakingFeedback =
        api.post("/v1/speaking/prompts/$promptId/attempt") {
            contentType(ContentType.parse("audio/wav"))
            setBody(wav)
            // Up to two minutes of speech goes through speech recognition on the server; the default limits are too short.
            timeout {
                socketTimeoutMillis = 240_000
                requestTimeoutMillis = 260_000
            }
        }.body()

    override suspend fun history(): List<SpeakingAttemptSummary> = api.get("/v1/speaking/attempts").body<SpeakingHistory>().attempts

    override suspend fun deleteAttempt(id: String) {
        api.delete("/v1/speaking/attempts/$id")
    }
}
