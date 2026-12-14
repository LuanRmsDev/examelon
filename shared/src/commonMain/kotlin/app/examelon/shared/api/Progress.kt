package app.examelon.shared.api

import kotlinx.serialization.Serializable

/** The level of one skill, from a test. [score] is on Examelon's internal 0–100 scale; [cefr] is its band (`A1`…`C2`). */
@Serializable
data class SkillLevel(val skill: String, val cefr: String, val score: Int)

/** What a test is: `placement` today, `mock` later. */
object TestKinds {
    const val PLACEMENT = "placement"
    const val MOCK = "mock"
}

/** One test the learner took: the outcome, and (for tests that have one) a review of every question. Never recordings. */
@Serializable
data class TestResult(
    val id: String,
    val kind: String,
    /** ISO-8601 instant. */
    val takenAt: String,
    val overall: SkillLevel,
    val skills: List<SkillLevel>,
    val durationSec: Int = 0,
    /** Whether `GET /v1/me/tests/{id}/review` has the questions of this test. Older tests have none. */
    val hasReview: Boolean = false,
    /** The exam code for a mock test (`toefl_ibt`); null for the placement test. */
    val exam: String? = null,
    /** The score on that exam's own scale ("2.5" for TOEFL iBT), when the exam has one. */
    val examScore: String? = null,
)

/** The learner's level at one moment; a new one is kept each time a level changes. */
@Serializable
data class LevelSnapshot(
    /** ISO-8601 instant. */
    val changedAt: String,
    val overall: SkillLevel,
    val skills: List<SkillLevel>,
)

/** `GET /v1/me/progress`: the current level, how it got there, and the tests behind it. Always estimates, never an official score. */
@Serializable
data class ProgressResponse(
    /** The latest snapshot, or null before the first test. */
    val current: LevelSnapshot? = null,
    /** Oldest first, so a graph can draw it as it is. */
    val history: List<LevelSnapshot> = emptyList(),
    /** Newest first. */
    val results: List<TestResult> = emptyList(),
    val placementsTaken: Int = 0,
)
