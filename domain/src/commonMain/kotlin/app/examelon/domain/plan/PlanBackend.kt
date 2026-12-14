package app.examelon.domain.plan

import app.examelon.shared.api.PlanResponse

/** What the app needs from the server about the learner's plan. A fake stands in for it in tests. */
interface PlanBackend {
    suspend fun plan(): PlanResponse
}
