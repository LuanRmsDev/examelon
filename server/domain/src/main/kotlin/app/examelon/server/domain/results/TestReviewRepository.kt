package app.examelon.server.domain.results

import app.examelon.shared.api.ReviewQuestion
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/** What the review of a finished test needs from storage. Everything is per learner, by the id from the verified token. */
interface TestReviewRepository {
    fun save(userId: String, resultId: String, questions: List<ReviewQuestion>, at: Instant)

    /** The learner's own review of a test, or null when there is none or it is not theirs. */
    fun find(userId: String, resultId: String): List<ReviewQuestion>?

    /** Which of the learner's tests have a review. */
    fun reviewedIds(userId: String): Set<String>
}

/** In memory: for the server without a database (local development) and for tests. */
class InMemoryTestReviewRepository : TestReviewRepository {
    private val rows = ConcurrentHashMap<String, Pair<String, List<ReviewQuestion>>>()
    override fun save(userId: String, resultId: String, questions: List<ReviewQuestion>, at: Instant) { rows[resultId] = userId to questions }
    override fun find(userId: String, resultId: String) = rows[resultId]?.takeIf { it.first == userId }?.second
    override fun reviewedIds(userId: String) = rows.filterValues { it.first == userId }.keys.toSet()
}
