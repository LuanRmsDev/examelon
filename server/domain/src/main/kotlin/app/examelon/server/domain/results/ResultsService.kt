package app.examelon.server.domain.results

import app.examelon.server.core.NotFound
import app.examelon.shared.api.LevelSnapshot
import app.examelon.shared.api.ProgressResponse
import app.examelon.shared.api.ReviewQuestion
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestKinds
import app.examelon.shared.api.TestResult
import app.examelon.shared.api.TestReview
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.Evidence
import app.examelon.shared.level.LevelEstimator
import app.examelon.shared.level.SkillEstimate
import java.time.Instant
import java.util.UUID

/**
 * Keeps the outcome of tests and the learner's level over time. Levels change **only** from tests (a decision of
 * `docs/14-plans-limits-and-progress-plan.md`): [record] is the one way in, and nothing here ever sees an answer.
 */
class ResultsService(
    private val repository: ResultsRepository,
    private val now: () -> Instant = Instant::now,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val reviews: TestReviewRepository = InMemoryTestReviewRepository(),
    /**
     * Whether the mock tests of an exam (by code) count toward the learner's level. An exam whose result cannot report every
     * level from A1 to C2 cannot place every learner, so its tests are kept and shown but leave the level alone.
     */
    private val countsTowardLevel: (exam: String) -> Boolean = { true },
) {
    /** Keeps the questions of a finished test so the learner can look at them again. */
    fun saveReview(userId: String, resultId: String, questions: List<ReviewQuestion>) = reviews.save(userId, resultId, questions, now())

    /** The learner's own review of one of their tests; anything else is "not found", so another learner's ids tell nothing. */
    fun review(userId: String, resultId: String): TestReview {
        val questions = reviews.find(userId, resultId) ?: throw NotFound("There is no review for this test.")
        val result = repository.results(userId, MAX_RESULTS).firstOrNull { it.id == resultId } ?: throw NotFound("There is no review for this test.")
        return TestReview(resultId, result.kind, result.takenAt, questions)
    }

    /**
     * Saves a test's outcome and, when a level changed, a new snapshot. [evidence] is the scored items per skill, each tagged with
     * its CEFR level. [exam] and [examScore] (the exam's own scale, from the measured skills) are kept for a mock test so Home can show a level per exam. Returns null when there was nothing to estimate (no skill had a scored item): nothing is saved then.
     */
    fun record(
        userId: String, kind: String, evidence: Map<String, List<Evidence>>, durationSec: Int,
        exam: String? = null, examScore: (Map<String, SkillEstimate>) -> String? = { null },
    ): TestResult? {
        val measured = evidence.mapNotNull { (skill, items) -> LevelEstimator.estimateSkill(items)?.let { skill to it } }.toMap()
        val overall = LevelEstimator.overall(measured) ?: return null
        val at = now()
        val result = TestResult(
            newId(), kind, at.toString(), level("overall", overall),
            measured.entries.sortedBy { it.key }.map { (skill, e) -> level(skill, e) }, durationSec.coerceAtLeast(0),
            exam = exam, examScore = examScore(measured),
        )
        repository.saveResult(userId, result, at)
        updateLevels(userId, at)
        return result
    }

    /**
     * The learner's level of each skill: the average of that skill's score in the newest placement test and in the newest mock test of
     * each exam that counts toward the level (an older sitting of the same test no longer counts). A skill none of those measured keeps the level of the last snapshot.
     */
    private fun updateLevels(userId: String, at: Instant) {
        val before = repository.latestSnapshot(userId)
        val previous = before?.skills.orEmpty().associateBy { it.skill }
        // Newest first, so the first of each kind is its latest sitting.
        val latest = repository.results(userId, MAX_RESULTS).distinctBy { it.kind to it.exam }
            .filter { r -> r.exam?.let(countsTowardLevel) ?: true }
        val scores = latest.flatMap { it.skills }.groupBy({ it.skill }, { it.score })
        // "speaking" was one skill before the tests measured fluency and pronunciation instead: it stops counting once they do.
        val splitSpeaking = "fluency" in scores || "pronunciation" in scores
        val settled = LinkedHashMap<String, SkillEstimate>()
        previous.values.filterNot { it.skill == "speaking" && splitSpeaking }.forEach { settled[it.skill] = SkillEstimate(it.score, Cefr.fromCode(it.cefr) ?: Cefr.from(it.score)) }
        for ((skill, list) in scores) {
            if (skill == "speaking" && splitSpeaking) continue
            val score = list.average().toInt()
            settled[skill] = SkillEstimate(score, Cefr.from(score))
        }
        val overall = LevelEstimator.overall(settled) ?: return
        val unchanged = before != null && before.overall.cefr == overall.cefr.name &&
            settled.all { (skill, e) -> previous[skill]?.cefr == e.cefr.name } && previous.keys == settled.keys
        if (unchanged) return
        repository.saveSnapshot(
            userId, newId(),
            LevelSnapshot(at.toString(), level("overall", overall), settled.entries.sortedBy { it.key }.map { (s, e) -> level(s, e) }), at,
        )
    }

    fun progress(userId: String): ProgressResponse {
        val history = repository.snapshots(userId, MAX_HISTORY)
        return ProgressResponse(
            current = history.lastOrNull(), history = history,
            results = reviews.reviewedIds(userId).let { reviewed -> repository.results(userId, MAX_RESULTS).map { it.copy(hasReview = it.id in reviewed) } },
            placementsTaken = repository.countResults(userId, TestKinds.PLACEMENT),
        )
    }

    fun placementsTaken(userId: String): Int = repository.countResults(userId, TestKinds.PLACEMENT)

    private fun level(skill: String, e: SkillEstimate) = SkillLevel(skill, e.cefr.name, e.score)

    private companion object {
        const val MAX_HISTORY = 200
        const val MAX_RESULTS = 100
    }
}
