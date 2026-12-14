package app.examelon.feature.plan

import app.examelon.shared.api.PlanResponse

/** What the screens show about the plan. [plan] is `null` until the server has answered. */
data class PlanState(
    val plan: PlanResponse? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
)

sealed interface PlanIntent {
    /** Ask the server (after signing in, and from "Try again"). */
    data object Load : PlanIntent

    /** Forget the plan (after signing out). */
    data object Clear : PlanIntent
}
