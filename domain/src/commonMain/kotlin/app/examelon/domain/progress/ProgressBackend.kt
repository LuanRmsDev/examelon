package app.examelon.domain.progress

import app.examelon.shared.api.ProgressResponse

/** What the app needs from the server about the learner's level and tests. A fake stands in for it in tests. */
interface ProgressBackend {
    suspend fun progress(): ProgressResponse
}
