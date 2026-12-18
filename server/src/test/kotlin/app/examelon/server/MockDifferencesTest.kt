package app.examelon.server

import app.examelon.server.domain.mock.cambridge.CambridgeC1Mock
import app.examelon.server.domain.mock.det.DetMock
import app.examelon.server.domain.mock.ielts.IeltsMock
import app.examelon.server.domain.mock.pte.PteAcademicMock
import app.examelon.server.domain.mock.toefl.ToeflMock
import app.examelon.server.domain.mock.toeic.ToeicMock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every mock test tells the learner, before it starts, how it differs from the real exam (`MockExamDefinition.differences`). */
class MockDifferencesTest {
    private val exams = listOf(ToeflMock, ToeicMock, IeltsMock, CambridgeC1Mock, DetMock, PteAcademicMock)

    @Test
    fun everyExamSaysHowItDiffersFromTheRealOne() {
        for (exam in exams) {
            val code = exam.profile.code
            assertTrue(exam.differences.size >= 4, "$code lists only ${exam.differences.size} differences")
            assertEquals(exam.differences.distinct(), exam.differences, "$code repeats a difference")
            for (line in exam.differences) {
                assertTrue(line.isNotBlank() && line.length <= 200, "$code: keep each difference to one short sentence or two: $line")
                assertTrue(line.first().isUpperCase() && line.last() == '.', "$code: a difference is a full sentence: $line")
            }
        }
    }
}
