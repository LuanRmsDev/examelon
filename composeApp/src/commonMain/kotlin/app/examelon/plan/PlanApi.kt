package app.examelon.plan

import app.examelon.core.ApiClient
import app.examelon.shared.api.PlanResponse
import app.examelon.core.read

/** What the app needs from the server about the learner's plan. A fake stands in for it in tests. */
interface PlanBackend {
    suspend fun plan(): PlanResponse
}

class PlanApi(private val api: ApiClient) : PlanBackend {
    override suspend fun plan(): PlanResponse = api.get("/v1/me/plan").read()
}
