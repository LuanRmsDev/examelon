package app.examelon.domain.listening

import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest

/** What the listening screens need from the server. A fake stands in for it in tests. */
interface ListeningBackend {
    suspend fun tests(exams: List<String>): ListeningTestList
    suspend fun test(id: String): ListeningTest
    suspend fun check(questionId: String, answer: List<String>): QuestionReview
    suspend fun submit(testId: String, request: SubmitRequest): ListeningResult
}
