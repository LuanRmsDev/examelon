package app.examelon.data.speaking

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.speaking.SpeakingBackend
import app.examelon.shared.api.SpeakingAttemptSummary
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingHistory
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

class SpeakingApi(private val api: ApiClient) : SpeakingBackend {
    override suspend fun prompts(task: SpeakingTask, seed: Long?, offset: Int, limit: Int): SpeakingPromptList =
        api.get("/v1/speaking/prompts") {
            parameter("task", task.wire)
            parameter("limit", limit)
            parameter("offset", offset)
            seed?.let { parameter("seed", it) }
        }.read()

    override suspend fun attempt(promptId: String, wav: ByteArray): SpeakingFeedback =
        api.post("/v1/speaking/prompts/$promptId/attempt") {
            contentType(ContentType.parse("audio/wav"))
            setBody(wav)
            // Up to two minutes of speech goes through speech recognition on the server; the default limits are too short.
            timeout {
                socketTimeoutMillis = 240_000
                requestTimeoutMillis = 260_000
            }
        }.read()

    override suspend fun history(): List<SpeakingAttemptSummary> = api.get("/v1/speaking/attempts").read<SpeakingHistory>().attempts

    override suspend fun deleteAttempt(id: String) {
        api.delete("/v1/speaking/attempts/$id")
    }
}
