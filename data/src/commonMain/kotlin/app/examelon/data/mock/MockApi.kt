package app.examelon.data.mock

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.mock.MockBackend
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockChecked
import app.examelon.shared.api.MockExamList
import app.examelon.shared.api.MockResult
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSession
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.MockSubmitted
import io.ktor.client.plugins.timeout
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

class MockApi(private val api: ApiClient) : MockBackend {
    override suspend fun exams(): MockExamList = api.get("/v1/mock/exams").read()

    override suspend fun start(exam: String): MockSession = api.post("/v1/mock/$exam/start").read()

    override suspend fun startSection(sessionId: String, section: Int): MockSectionStart = api.post("/v1/mock/$sessionId/sections/$section/start").read<MockSectionStart>().withAddresses()

    override suspend fun submit(sessionId: String, section: Int, request: MockSubmit): MockSubmitted =
        api.post("/v1/mock/$sessionId/sections/$section/submit") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.read<MockSubmitted>().let { it.copy(next = it.next?.withAddresses()) }

    override suspend fun check(sessionId: String, section: Int, request: MockCheck): MockChecked =
        api.post("/v1/mock/$sessionId/sections/$section/check") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.read()

    override suspend fun speak(sessionId: String, index: Int, wav: ByteArray) {
        api.post("/v1/mock/$sessionId/speaking/$index") {
            contentType(ContentType.parse("audio/wav"))
            setBody(wav)
            // Scoring runs speech recognition on the server, which can take well over the 10 seconds some engines allow by default,
            // and an exam answer can last two minutes.
            timeout {
                socketTimeoutMillis = 90_000
                requestTimeoutMillis = 120_000
            }
        }
    }

    override suspend fun finish(sessionId: String): MockResult = api.post("/v1/mock/$sessionId/finish") {
        timeout { requestTimeoutMillis = 60_000; socketTimeoutMillis = 60_000 }
    }.read()

    /** A path on the API (no CDN for that audio) becomes a full address for the player. */
    private fun MockSectionStart.withAddresses(): MockSectionStart = copy(
        parts = parts.map { p -> p.copy(set = p.set.copy(items = p.set.items.map { q -> q.audioUrl?.takeIf { it.startsWith("/") }?.let { q.copy(audioUrl = api.baseUrl + it) } ?: q })) },
        speaking = speaking.map { s ->
            s.copy(audioUrl = s.audioUrl?.let { if (it.startsWith("/")) api.baseUrl + it else it }, imageUrl = s.imageUrl?.let { if (it.startsWith("/")) api.baseUrl + it else it })
        },
    )
}
