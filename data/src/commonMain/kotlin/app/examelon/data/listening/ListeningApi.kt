package app.examelon.data.listening

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.listening.ListeningBackend
import app.examelon.shared.api.CheckRequest
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

class ListeningApi(private val api: ApiClient) : ListeningBackend {
    // Every listening call needs a signed-in learner: the tests are not served to visitors.
    override suspend fun tests(exams: List<String>): ListeningTestList =
        api.get("/v1/listening/tests") { exams.forEach { parameter("exam", it) } }.read()

    override suspend fun test(id: String): ListeningTest = api.get("/v1/listening/tests/$id").read()

    override suspend fun check(questionId: String, answer: List<String>): QuestionReview =
        api.post("/v1/listening/questions/$questionId/check") {
            contentType(ContentType.Application.Json); setBody(CheckRequest(answer))
        }.read()

    override suspend fun submit(testId: String, request: SubmitRequest): ListeningResult =
        api.post("/v1/listening/tests/$testId/submit") {
            contentType(ContentType.Application.Json); setBody(request)
        }.read()
}
