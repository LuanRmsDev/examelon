package app.examelon.server.domain.plan

import app.examelon.shared.api.PlanLimits
import app.examelon.shared.api.PlanNames
import app.examelon.shared.api.PlanResponse
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * The numbers behind each plan, in one place. `null` is no limit. Free users have unlimited practice, one test a day and
 * one placement test ever; premium has no caps (docs/14). The limits are enforced by the usage counters, not here.
 */
object PlanRules {
    val FREE = PlanLimits(testsPerDay = 1, practicePerDay = null, placementTests = 1)
    val PREMIUM = PlanLimits()
}

/** Statuses that still give premium; `expired` never does. A canceled plan stays premium until its period ends. */
private val PREMIUM_STATUSES = setOf("active", "grace", "canceled")

/**
 * Decides who is premium. The only thing the rest of the server asks is [planOf] or [isPremium]: where a plan came from
 * (an administrator, a store, a card) does not matter to a feature that enforces a limit.
 */
class PlanService(private val repository: PlanRepository, private val clock: Clock = Clock.systemUTC(), private val limitsCacheFor: Duration = Duration.ofSeconds(15)) {
    private class Cached(val limits: PlanLimits, val at: Instant)
    @Volatile private var cached: Cached? = null

    /**
     * The free plan's limits: what the dashboard set, else [PlanRules.FREE]. Read from the database at most once per
     * [limitsCacheFor], because every practice and test start asks. A change in the dashboard reaches every request within that time.
     */
    fun freeLimits(): PlanLimits {
        val now = clock.instant()
        cached?.let { if (Duration.between(it.at, now) < limitsCacheFor) return it.limits }
        // A database that cannot be read must not stop learners practicing: keep the last known limits, or the defaults.
        val fresh = runCatching { repository.freeLimits() ?: PlanRules.FREE }.getOrElse { cached?.limits ?: PlanRules.FREE }
        cached = Cached(fresh, now)
        return fresh
    }

    fun planOf(userId: String): PlanResponse {
        val sub = activeSubscription(userId) ?: return PlanResponse(PlanNames.FREE, limits = freeLimits())
        return PlanResponse(PlanNames.PREMIUM, sub.source, sub.currentPeriodEnd?.toString(), PlanRules.PREMIUM)
    }

    fun isPremium(userId: String): Boolean = activeSubscription(userId) != null

    private fun activeSubscription(userId: String): StoredSubscription? =
        repository.subscription(userId)?.takeIf { isActive(it, clock.instant()) }

    companion object {
        fun isActive(sub: StoredSubscription, now: Instant): Boolean =
            sub.plan == PlanNames.PREMIUM && sub.status in PREMIUM_STATUSES && (sub.currentPeriodEnd == null || sub.currentPeriodEnd.isAfter(now))
    }
}
