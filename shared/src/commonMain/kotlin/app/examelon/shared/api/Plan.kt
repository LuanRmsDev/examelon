package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** The names of the plans on the wire. A string, not an enum, so an older app does not fail on a plan it does not know. */
object PlanNames {
    const val FREE = "free"
    const val PREMIUM = "premium"
}

/** What a plan allows. `null` means no limit. Counted per day (UTC) unless the name says otherwise. */
@Serializable
data class PlanLimits(
    val testsPerDay: Int? = null,
    val practicePerDay: Int? = null,
    /** How many placement tests in total. */
    val placementTests: Int? = null,
)

/** `GET /v1/me/plan`: what the signed-in learner may do. The app only displays it; the server enforces it. */
@Serializable
data class PlanResponse(
    val plan: String,
    /** `admin`, `store` or `stripe` for a premium plan; `null` for free. */
    val source: String? = null,
    /** When premium ends or renews (ISO-8601), or `null` for free and for a plan with no end. */
    val renewsAt: String? = null,
    val limits: PlanLimits,
)
