package app.examelon.feature.progress

import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import kotlin.test.Test
import kotlin.test.assertEquals

class PastTestsTest {
    private fun result(kind: String, exam: String? = null) = TestResult("r", kind, "2026-12-14T10:00:00Z", SkillLevel("overall", "B1", 40), emptyList(), exam = exam)

    @Test
    fun eachKindOfTestKeepsOnlyItsOwnResults() {
        val all = listOf(result("placement"), result("mock", "toefl_ibt"), result("mock", "toeic_lr"), result("mock"))
        assertEquals(listOf("placement"), all.filter { isPastTestOf(it, "placement") }.map { it.kind })
        assertEquals(listOf("toefl_ibt"), all.filter { isPastTestOf(it, "toefl_ibt") }.map { it.exam })
        assertEquals(emptyList(), all.filter { isPastTestOf(it, "ielts_academic") })
    }
}
