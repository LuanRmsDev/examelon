package app.examelon.data.progress

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.progress.ProgressBackend
import app.examelon.shared.api.ProgressResponse

class ProgressApi(private val api: ApiClient) : ProgressBackend {
    override suspend fun progress(): ProgressResponse = api.get("/v1/me/progress").read()
}
