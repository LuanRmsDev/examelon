package app.examelon.server.domain.limits

import app.examelon.server.core.DomainException
import app.examelon.server.core.LimitReached
import app.examelon.server.domain.plan.PlanService
import app.examelon.shared.api.PlanUsage
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The daily limits of the free plan, enforced here and nowhere else. Premium is not limited and not counted. A day is a UTC
 * day, and everything resets at 00:00 UTC. The routes call [consume] when something starts; the services know nothing about it.
 */
class UsageService(
    private val plans: PlanService,
    private val repository: UsageRepository,
    private val clock: Clock = Clock.systemUTC(),
    /** The same thing started again within this time (a reload, a retry) is the same start and counts once. */
    private val sameStartWithin: Duration = Duration.ofMinutes(15),
) {
    private val recent = HashMap<String, Instant>()
    private var purgedOn: LocalDate? = null

    /**
     * Counts one start of [metric] for [userId], or throws [LimitReached] when a free learner has used the day's allowance.
     * [startKey] names what was started (a set id): starting the same thing again soon after does not count twice.
     */
    fun consume(userId: String, metric: String, startKey: String? = null) {
        val limit = limitOf(userId, metric) ?: return
        val now = clock.instant()
        if (startKey != null && alreadyStarted("$userId|$metric|$startKey", now)) return
        purgeOldDays()
        if (repository.tryConsume(userId, metric, today(), limit) == null) {
            throw LimitReached(message(metric, limit), metric, resetsAt())
        }
        if (startKey != null) remember("$userId|$metric|$startKey", now)
    }

    /** Counts a start, runs [block], and gives the count back when [block] fails for a reason that is not the learner's doing. */
    suspend fun <T> counted(userId: String, metric: String, block: suspend () -> T): T {
        val limit = withContext(Dispatchers.IO) { limitOf(userId, metric)?.also { consume(userId, metric) } }
        try {
            return block()
        } catch (e: DomainException) {
            if (limit != null) withContext(Dispatchers.IO) { repository.refund(userId, metric, today()) }
            throw e
        }
    }

    /** What a free learner has used today; `null` for premium. */
    fun usageOf(userId: String): PlanUsage? {
        if (plans.isPremium(userId)) return null
        val counts = repository.counts(userId, today())
        return PlanUsage(counts[Metrics.PRACTICE] ?: 0, counts[Metrics.TEST] ?: 0, resetsAt().toString())
    }

    /** The next 00:00 UTC. */
    fun resetsAt(): Instant = today().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)

    private fun limitOf(userId: String, metric: String): Int? {
        // The cheap, cached check first: with no limit on this metric, who is premium does not matter and costs no query.
        val limit = when (metric) {
            Metrics.PRACTICE -> plans.freeLimits().practicePerDay // null while free practice is unlimited: such a start is not counted at all
            Metrics.TEST -> plans.freeLimits().testsPerDay
            else -> error("Unknown metric $metric")
        }
        if (limit == null || plans.isPremium(userId)) return null
        return limit
    }

    private fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)

    private fun message(metric: String, limit: Int) = when (metric) {
        Metrics.TEST -> "You have used today's free test. It comes back at 00:00 UTC, or go Premium for unlimited tests."
        else -> "You have used today's $limit free practice exercises. They come back at 00:00 UTC, or go Premium for unlimited practice."
    }

    private fun alreadyStarted(key: String, now: Instant): Boolean = synchronized(recent) {
        val at = recent[key] ?: return false
        if (Duration.between(at, now) < sameStartWithin) true else { recent.remove(key); false }
    }

    private fun remember(key: String, now: Instant) = synchronized(recent) {
        if (recent.size > MAX_REMEMBERED) recent.entries.removeAll { Duration.between(it.value, now) >= sameStartWithin }
        recent[key] = now
    }

    /** Once per UTC day, drop the counters of earlier days (kept a week for any support question). */
    private fun purgeOldDays() {
        val day = today()
        if (purgedOn == day) return
        purgedOn = day
        runCatching { repository.purgeBefore(day.minusDays(7)) }
    }

    private companion object { const val MAX_REMEMBERED = 20_000 }
}

/** Runs [block] as one counted practice start when there is a [UsageService], and plainly when there is none (local development, tests). */
suspend fun <T> UsageService?.practice(userId: String, block: suspend () -> T): T =
    if (this == null) block() else counted(userId, Metrics.PRACTICE, block)
