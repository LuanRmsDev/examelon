package app.examelon.shared.exercise

import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HighlightAnswersTest {
    private val passage = "The bridge was closed,  because of repairs. Traffic moved slowly."
    private val item = ExerciseItem("q1", ExerciseEngine.HIGHLIGHT, "Why was the bridge closed?")

    @Test
    fun theSelectedWordsAndTheirRangeAreTheAnswer() {
        assertEquals(listOf("because of repairs.", "4:6"), ExerciseAnswers.highlight(passage, 4, 6))
        assertEquals(listOf("because of repairs.", "4:6"), ExerciseAnswers.highlight(passage, 6, 4), "either order")
        assertEquals(4..6, ExerciseAnswers.highlightRange(listOf("because of repairs.", "4:6")))
    }

    @Test
    fun aRangeOutsideThePassageIsKeptInside() {
        assertEquals("slowly.", ExerciseAnswers.highlight(passage, 99, 99).first())
        assertEquals(emptyList(), ExerciseAnswers.highlight("", 0, 3))
    }

    @Test
    fun aBrokenOrMissingRangeIsNoSelection() {
        assertNull(ExerciseAnswers.highlightRange(emptyList()))
        assertNull(ExerciseAnswers.highlightRange(listOf("x", "nonsense")))
        assertNull(ExerciseAnswers.highlightRange(listOf("x", "5:2")))
    }

    @Test
    fun aHighlightHasTwoSlotsAndCountsAsAnsweredOnceWordsAreSelected() {
        assertEquals(2, item.slotCount)
        assertTrue(ExerciseAnswers.answered(item, ExerciseAnswers.highlight(passage, 0, 1)))
        assertEquals(false, ExerciseAnswers.answered(item, listOf("", "")))
        assertEquals("because of repairs.", ExerciseAnswers.describe(item, ExerciseAnswers.highlight(passage, 4, 6)))
    }
}
