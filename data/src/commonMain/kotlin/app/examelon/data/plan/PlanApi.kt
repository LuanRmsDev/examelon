package app.examelon.data.plan

import app.examelon.core.ApiClient
import app.examelon.core.read
import app.examelon.domain.plan.PlanBackend
import app.examelon.shared.api.PlanResponse

class PlanApi(private val api: ApiClient) : PlanBackend {
    override suspend fun plan(): PlanResponse = api.get("/v1/me/plan").read()
}
