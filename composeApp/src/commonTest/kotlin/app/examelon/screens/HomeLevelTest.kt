package app.examelon.screens

import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeLevelTest {
    private fun result(kind: String, at: String, cefr: String, exam: String? = null, score: String? = null) =
        TestResult("id-$at-$kind", kind, at, SkillLevel("overall", cefr, 50), emptyList(), exam = exam, examScore = score)

    private val names = mapOf("toefl_ibt" to "TOEFL iBT", "toeic_lr" to "TOEIC Listening & Reading")

    @Test
    fun theNewestResultOfEachKindOfTestIsShownWithThePlacementFirst() {
        val results = listOf( // newest first
            result("mock", "2026-12-14T10:00:00Z", "B2", "toefl_ibt", "4.0"),
            result("placement", "2026-12-13T10:00:00Z", "B1"),
            result("mock", "2026-12-12T10:00:00Z", "A2", "toefl_ibt", "2.0"),
            result("placement", "2026-12-11T10:00:00Z", "A2"),
        )
        assertEquals(
            listOf(ExamLevel("placement", "Placement test", "B1", null, "2026-12-13"), ExamLevel("toefl_ibt", "TOEFL iBT", "B2", "4.0", "2026-12-14")),
            results.toExamLevels(names),
        )
    }

    @Test
    fun anExamTheLearnerHasNotTakenIsLeftOutAndNoResultsShowNothing() {
        assertEquals(emptyList(), emptyList<TestResult>().toExamLevels(names))
        assertEquals(listOf("Placement test"), listOf(result("placement", "2026-12-13T10:00:00Z", "B1")).toExamLevels(names).map { it.name })
    }

    @Test
    fun aMockTestOfAnExamTheAppDoesNotKnowIsLeftOut() {
        assertEquals(emptyList(), listOf(result("mock", "2026-12-14T10:00:00Z", "B2", "old_exam")).toExamLevels(names))
    }
}
