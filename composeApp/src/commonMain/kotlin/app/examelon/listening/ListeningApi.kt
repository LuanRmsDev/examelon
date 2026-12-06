package app.examelon.listening

import app.examelon.core.ApiClient
import app.examelon.shared.api.CheckRequest
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/** What the listening screens need from the server. A fake stands in for it in tests. */
interface ListeningBackend {
    suspend fun tests(exams: List<String>): ListeningTestList
    suspend fun test(id: String): ListeningTest
    suspend fun check(questionId: String, answer: List<String>): QuestionReview
    suspend fun submit(testId: String, request: SubmitRequest): ListeningResult
}

class ListeningApi(private val api: ApiClient) : ListeningBackend {
    // Every listening call needs a signed-in learner: the tests are not served to visitors.
    override suspend fun tests(exams: List<String>): ListeningTestList =
        api.get("/v1/listening/tests") { exams.forEach { parameter("exam", it) } }.body()

    override suspend fun test(id: String): ListeningTest = api.get("/v1/listening/tests/$id").body()

    override suspend fun check(questionId: String, answer: List<String>): QuestionReview =
        api.post("/v1/listening/questions/$questionId/check") {
            contentType(ContentType.Application.Json); setBody(CheckRequest(answer))
        }.body()

    override suspend fun submit(testId: String, request: SubmitRequest): ListeningResult =
        api.post("/v1/listening/tests/$testId/submit") {
            contentType(ContentType.Application.Json); setBody(request)
        }.body()
}
