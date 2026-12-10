package app.examelon.speaking

import app.examelon.core.ApiClient
import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingHistory
import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** What the Speaking screens need from the server. A fake stands in for it in tests. */
interface SpeakingBackend {
    suspend fun prompts(task: SpeakingTask): List<SpeakingPrompt>

    /** Sends a WAV recording and returns the feedback. Throws `ApiException` with a readable message when it fails. */
    suspend fun attempt(promptId: String, wav: ByteArray): SpeakingFeedback
    suspend fun history(): List<SpeakingAttemptSummary>
    suspend fun deleteAttempt(id: String)
}

class SpeakingApi(private val api: ApiClient) : SpeakingBackend {
    override suspend fun prompts(task: SpeakingTask): List<SpeakingPrompt> =
        api.get("/v1/speaking/prompts") {
            parameter("task", task.wire)
            parameter("limit", PROMPT_LIMIT)
        }.body<SpeakingPromptList>().prompts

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

    private companion object {
        const val PROMPT_LIMIT = 50
    }
}
