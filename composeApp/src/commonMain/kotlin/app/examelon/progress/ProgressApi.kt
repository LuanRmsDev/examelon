package app.examelon.progress

import app.examelon.core.ApiClient
import app.examelon.shared.api.ProgressResponse
import io.ktor.client.call.body

/** What the app needs from the server about the learner's level and tests. A fake stands in for it in tests. */
interface ProgressBackend {
    suspend fun progress(): ProgressResponse
}

class ProgressApi(private val api: ApiClient) : ProgressBackend {
    override suspend fun progress(): ProgressResponse = api.get("/v1/me/progress").body()
}
