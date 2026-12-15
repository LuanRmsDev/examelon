package app.examelon.server.domain.plan

import app.examelon.shared.api.PlanLimits
import java.time.Instant

/** One row of `subscriptions`. A learner with none is on the free plan. */
data class StoredSubscription(
    val userId: String,
    val plan: String,
    val source: String,
    val status: String,
    /** `null`: the plan has no end. */
    val currentPeriodEnd: Instant?,
    val note: String?,
    val updatedAt: Instant,
    /** From the payment provider: when it says the change happened. `null` for a grant by hand. */
    val providerEventAt: Instant? = null,
)

/** What [PlanService] needs from storage. A fake stands in for it in tests. */
interface PlanRepository {
    fun subscription(userId: String): StoredSubscription?

    /** Inserts or replaces the learner's row. */
    fun save(subscription: StoredSubscription)

    /** Removes the row; true when there was one. */
    fun delete(userId: String): Boolean

    /** Premium rows, newest change first, at most [limit]. */
    fun recent(limit: Int): List<StoredSubscription>

    fun count(): Int

    /** The free plan's limits as set in the dashboard, or `null` when none were set (the defaults in [PlanRules] apply). */
    fun freeLimits(): PlanLimits? = null

    /** Replaces the free plan's limits. [by] is the admin's e-mail, kept with the row. */
    fun saveFreeLimits(limits: PlanLimits, by: String) = Unit
}

/** Used when the server runs without a database (local development): nobody has a premium record, so everyone is on the free plan. */
object NoPlans : PlanRepository {
    override fun subscription(userId: String): StoredSubscription? = null
    override fun save(subscription: StoredSubscription) = Unit
    override fun delete(userId: String) = false
    override fun recent(limit: Int): List<StoredSubscription> = emptyList()
    override fun count() = 0
}
