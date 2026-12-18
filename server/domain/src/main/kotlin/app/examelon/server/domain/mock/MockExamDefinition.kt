package app.examelon.server.domain.mock

import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockScore
import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.level.SkillEstimate

/**
 * Where the questions of one task type come from: published sets of these skills and topics (and, when given, only items of these engines).
 * [taggedFor] limits it to sets that name the exam in their `exams`: shared grammar or reading content is used only where it was written for the exam.
 */
class TaskSource(val skills: List<ExerciseSkill>, val topics: Set<String>, val engines: Set<ExerciseEngine>? = null, val taggedFor: String? = null)

/** What a finished mock test says about the learner on the exam's own scale. [overall] and [sections] are empty when a section was not taken. */
class MockScoreReport(val scale: String, val overall: MockScore?, val sections: List<MockScore>, val notes: List<String>)

/**
 * Everything that belongs to one exam and to no other: its format, where each task's questions come from, and how the learner's skills
 * become the exam's scale. The mock test service knows only this interface, so an exam is added by writing one definition in its own
 * package (`mock/<exam>/`) and listing it where the server is wired. Exams never refer to each other.
 */
interface MockExamDefinition {
    val profile: ExamProfile

    /** The source of each [app.examelon.shared.exam.ExamTask.type] of the profile that is built from sets. Speaking tasks are handled by the service. */
    val sources: Map<String, TaskSource>

    /**
     * How this mock test differs from the real exam and what it leaves out, one short sentence each in words a learner reads: shown
     * before the test starts. Required, so every exam says it; keep it in step with the known gaps in `exams/<exam>/README.md`.
     */
    val differences: List<String>

    /** The result on the exam's scale from the learner's estimated skills (keyed by skill name, as in the level estimator). */
    fun report(skills: Map<String, SkillEstimate>): MockScoreReport
}
