package app.examelon.domain.review

import app.examelon.shared.api.TestReview

/** What the review screen needs from the server. A fake stands in for it in tests. */
interface ReviewBackend {
    suspend fun review(resultId: String): TestReview
}
