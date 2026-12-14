package app.examelon.server.domain.results

import app.examelon.shared.api.LevelSnapshot
import app.examelon.shared.api.TestResult
import java.time.Instant

/** What results and levels need from storage. Everything is per learner, by the id from the verified token. */
interface ResultsRepository {
    fun saveResult(userId: String, result: TestResult, takenAt: Instant)
    fun saveSnapshot(userId: String, id: String, snapshot: LevelSnapshot, changedAt: Instant)

    /** The learner's latest level, or null before their first test. */
    fun latestSnapshot(userId: String): LevelSnapshot?

    /** Oldest first. */
    fun snapshots(userId: String, limit: Int): List<LevelSnapshot>

    /** Newest first. */
    fun results(userId: String, limit: Int): List<TestResult>
    fun countResults(userId: String, kind: String): Int
}

/** Results in memory: for the server without a database (local development). A restart forgets them. */
class InMemoryResultsRepository : ResultsRepository {
    private val results = ArrayList<Pair<String, TestResult>>()
    private val snapshots = ArrayList<Pair<String, LevelSnapshot>>()

    override fun saveResult(userId: String, result: TestResult, takenAt: Instant) { synchronized(results) { results += userId to result } }
    override fun saveSnapshot(userId: String, id: String, snapshot: LevelSnapshot, changedAt: Instant) { synchronized(snapshots) { snapshots += userId to snapshot } }
    override fun latestSnapshot(userId: String) = synchronized(snapshots) { snapshots.lastOrNull { it.first == userId }?.second }
    override fun snapshots(userId: String, limit: Int) = synchronized(snapshots) { snapshots.filter { it.first == userId }.map { it.second }.takeLast(limit) }
    override fun results(userId: String, limit: Int) = synchronized(results) { results.filter { it.first == userId }.map { it.second }.asReversed().take(limit) }
    override fun countResults(userId: String, kind: String) = synchronized(results) { results.count { it.first == userId && it.second.kind == kind } }
}
