package app.examelon.server.domain.limits

import java.time.LocalDate

/** The names of the counters. They are also the values the `usage_counters` table accepts. */
object Metrics {
    const val PRACTICE = "practice_started"
    const val TEST = "test_started"
}

/** What [UsageService] needs from storage: daily counters per learner. A fake or the in-memory one stands in for it in tests. */
interface UsageRepository {
    /**
     * Adds one to the counter if it is below [limit], in one atomic step, and returns the new count. Returns null, and
     * changes nothing, when the counter is already at the limit: two requests at the same moment cannot both pass the last slot.
     */
    fun tryConsume(userId: String, metric: String, day: LocalDate, limit: Int): Int?

    /** Gives one back (a start that failed before it did any work). Never goes below zero. */
    fun refund(userId: String, metric: String, day: LocalDate)

    /** Today's counts by metric; a metric not used yet is missing. */
    fun counts(userId: String, day: LocalDate): Map<String, Int>

    /** Deletes the counters of days before [day]. */
    fun purgeBefore(day: LocalDate)
}

/** Counters in memory: for the server without a database (local development) and for tests. A restart clears them. */
class InMemoryUsageRepository : UsageRepository {
    private val used = HashMap<Triple<String, String, LocalDate>, Int>()

    override fun tryConsume(userId: String, metric: String, day: LocalDate, limit: Int): Int? = synchronized(used) {
        val key = Triple(userId, metric, day)
        val now = used[key] ?: 0
        if (now >= limit) null else (now + 1).also { used[key] = it }
    }

    override fun refund(userId: String, metric: String, day: LocalDate) {
        synchronized(used) {
            val key = Triple(userId, metric, day)
            val now = used[key] ?: return
            if (now > 0) used[key] = now - 1
        }
    }

    override fun counts(userId: String, day: LocalDate): Map<String, Int> = synchronized(used) {
        used.filterKeys { it.first == userId && it.third == day }.entries.associate { it.key.second to it.value }
    }

    override fun purgeBefore(day: LocalDate) {
        synchronized(used) { used.keys.removeAll { it.third.isBefore(day) } }
    }
}
