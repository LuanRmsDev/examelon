package app.examelon.listening

import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListeningSessionTest {
    private val single = ListeningQuestion("q1", ListeningEngine.MULTIPLE_CHOICE, "?", listOf(ChoiceOption("a", "A"), ChoiceOption("b", "B")))
    private val multi = ListeningQuestion(
        "q2", ListeningEngine.MULTIPLE_CHOICE, "?", listOf(ChoiceOption("a", "A"), ChoiceOption("b", "B"), ChoiceOption("c", "C")), selectCount = 2,
    )
    private val gaps = ListeningQuestion("q3", ListeningEngine.FILL_BLANKS, "?", slotLabels = listOf("Name", "Room"))

    private fun test(limit: Int?, timeLimitSec: Int? = 10) = ListeningTest(
        ListeningTestSummary("t", "ielts_academic", "Test", "mini", 4, timeLimitSec),
        listOf(
            ListeningPart("p1", "Part 1", accent = "UK", durationMs = 1000, audioUrl = "u1", replayLimit = limit, questions = listOf(single, multi)),
            ListeningPart("p2", "Part 2", accent = "US", durationMs = 1000, audioUrl = "u2", questions = listOf(gaps)),
        ),
    )

    @Test
    fun aSingleAnswerQuestionSwapsThePick() {
        val s = ListeningSession(test(null), TestMode.PRACTICE)
        s.choose(single, "a"); s.choose(single, "b")
        assertEquals(listOf("b"), s.answer(single))
    }

    @Test
    fun aMultipleAnswerQuestionTogglesAndStopsAtItsLimit() {
        val s = ListeningSession(test(null), TestMode.PRACTICE)
        s.choose(multi, "a"); s.choose(multi, "b"); s.choose(multi, "c")
        assertEquals(listOf("a", "b"), s.answer(multi))
        s.choose(multi, "a")
        assertEquals(listOf("b"), s.answer(multi))
        s.choose(multi, "c")
        assertEquals(listOf("b", "c"), s.answer(multi))
    }

    @Test
    fun typedSlotsKeepTheirPosition() {
        val s = ListeningSession(test(null), TestMode.PRACTICE)
        s.setSlot(gaps, 1, "24")
        assertEquals(listOf("", "24"), s.answer(gaps))
        s.setSlot(gaps, 0, "Patel")
        assertEquals(listOf("Patel", "24"), s.answer(gaps))
        assertTrue(s.isAnswered(gaps))
        assertEquals(1, s.answeredCount) // the gap question counts once; the choice questions are unanswered
    }

    @Test
    fun examModeEnforcesTheReplayLimitPerRecording() {
        val s = ListeningSession(test(limit = 1), TestMode.EXAM)
        val p1 = s.part
        assertEquals(1, s.playsLeft(p1))
        assertTrue(s.registerPlay(p1))
        assertFalse(s.canPlay(p1))
        assertFalse(s.registerPlay(p1))
        assertEquals(1, s.playsOf(p1))
        assertEquals(0, s.playsLeft(p1))
    }

    @Test
    fun practiceModeNeverLimitsPlays() {
        val s = ListeningSession(test(limit = 1), TestMode.PRACTICE)
        repeat(5) { assertTrue(s.registerPlay(s.part)) }
        assertEquals(null, s.playsLeft(s.part))
    }

    @Test
    fun anExamOnlyMovesForward() {
        val exam = ListeningSession(test(null), TestMode.EXAM)
        exam.next(); exam.back()
        assertEquals(1, exam.partIndex)
        val practice = ListeningSession(test(null), TestMode.PRACTICE)
        practice.next(); practice.back()
        assertEquals(0, practice.partIndex)
        practice.next(); practice.next()
        assertEquals(1, practice.partIndex, "stops on the last part")
    }

    @Test
    fun theClockRunsOnlyInExamModeAndStopsAtZero() {
        val practice = ListeningSession(test(null), TestMode.PRACTICE)
        assertEquals(null, practice.remainingSec)
        val exam = ListeningSession(test(null, timeLimitSec = 2), TestMode.EXAM)
        exam.tick()
        assertFalse(exam.expired)
        exam.tick(); exam.tick()
        assertEquals(0, exam.remainingSec)
        assertTrue(exam.expired)
        assertEquals("00:00", formatClock(exam.remainingSec!!))
        assertEquals("07:05", formatClock(425))
    }

    @Test
    fun theSubmissionListsEveryQuestionAndCountsOnlyRepeatPlays() {
        val s = ListeningSession(test(null), TestMode.EXAM)
        s.choose(single, "a")
        s.registerPlay(s.part); s.registerPlay(s.part); s.registerPlay(s.part)
        s.tick(); s.tick()
        val request = s.submission()
        assertEquals("exam", request.mode)
        assertEquals(listOf("q1", "q2", "q3"), request.answers.map { it.questionId })
        assertEquals(listOf("a"), request.answers[0].answer)
        assertEquals(emptyList(), request.answers[1].answer)
        assertEquals(2, request.replaysUsed)
        assertEquals(2, request.durationSec)
    }
}
