package app.examelon.screens

import app.examelon.shared.api.LevelSnapshot
import app.examelon.shared.api.TestKinds
import app.examelon.shared.api.TestResult
import app.examelon.ui.components.cefrName
import app.examelon.ui.components.dateOf
import app.examelon.ui.components.skillKindOf

/** What Home's level card shows for a learner's latest level. Skills the server has no level for are left out, not shown as zero. */
fun LevelSnapshot.toPlacement(): Placement = Placement(
    overall = overall.cefr,
    overallName = cefrName(overall.cefr),
    source = "All your tests",
    levels = skills.mapNotNull { s -> skillKindOf(s.skill)?.let { it to s.cefr } },
)

/** The level a learner got the last time they took the placement test, or one exam's mock test. */
/** [key] is `placement` or the exam code: what the past-tests screen needs to list this kind of test. */
data class ExamLevel(val key: String, val name: String, val cefr: String, val score: String?, val date: String)

/**
 * One row per kind of test the learner has taken: the placement test first, then each exam in the order of [examNames] (exam code to
 * the name shown). Only the newest result of each counts. [results] is newest first, as the server sends it; exams without a name here are left out.
 */
fun List<TestResult>.toExamLevels(examNames: Map<String, String>): List<ExamLevel> {
    fun of(key: String, name: String, r: TestResult?) = r?.let { ExamLevel(key, name, it.overall.cefr, it.examScore, dateOf(it.takenAt)) }
    val placement = of(TestKinds.PLACEMENT, "Placement test", firstOrNull { it.kind == TestKinds.PLACEMENT })
    val exams = examNames.map { (code, name) -> of(code, name, firstOrNull { it.kind == TestKinds.MOCK && it.exam == code }) }
    return listOfNotNull(placement) + exams.filterNotNull()
}
