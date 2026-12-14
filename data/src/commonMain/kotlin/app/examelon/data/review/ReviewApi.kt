package app.examelon.data.review

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.review.ReviewBackend
import app.examelon.shared.api.TestReview

class ReviewApi(private val api: ApiClient) : ReviewBackend {
    override suspend fun review(resultId: String): TestReview {
        val review = api.get("/v1/me/tests/$resultId/review").read<TestReview>()
        // A path on the API (no CDN configured) becomes a full address for the player.
        fun full(url: String?) = url?.takeIf { it.startsWith("/") }?.let { api.baseUrl + it } ?: url
        return review.copy(
            questions = review.questions.map { q ->
                q.copy(item = q.item?.let { it.copy(audioUrl = full(it.audioUrl)) }, speaking = q.speaking?.let { it.copy(audioUrl = full(it.audioUrl)) })
            },
        )
    }
}
