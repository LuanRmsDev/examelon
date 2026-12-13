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
    /** What a free learner has used today; `null` for premium, which is not counted. */
    val usage: PlanUsage? = null,
    /** How many placement tests the learner has taken. Home shows the placement card only while this is 0. */
    val placementsTaken: Int = 0,
)

/** What has been used since 00:00 UTC. [resetsAt] is when the counters start again (ISO-8601). */
@Serializable
data class PlanUsage(
    val practiceToday: Int = 0,
    val testsToday: Int = 0,
    val resetsAt: String,
)

/** The body of a `429` that is a daily limit and not a rate limit. */
@Serializable
data class LimitReachedError(
    val error: String,
    val code: String = LIMIT_REACHED,
    /** Which counter ran out: `practice_started` or `test_started`. */
    val metric: String,
    val resetsAt: String,
) {
    companion object { const val LIMIT_REACHED = "limit_reached" }
}
