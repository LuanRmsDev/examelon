package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ListeningEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListeningScoringTest {
    private fun score(engine: ListeningEngine, key: AnswerKey, vararg answer: String, max: Double = 1.0) =
        ListeningScoring.score(engine, key, answer.toList(), max)

    @Test
    fun singleChoiceIsAllOrNothing() {
        val key = AnswerKey(correct = listOf("b"))
        assertTrue(score(ListeningEngine.MULTIPLE_CHOICE, key, "b").correct)
        assertEquals(0.0, score(ListeningEngine.MULTIPLE_CHOICE, key, "a").earned)
        assertEquals(0.0, score(ListeningEngine.MULTIPLE_CHOICE, key).earned)
        assertTrue(score(ListeningEngine.TRUE_FALSE_NG, AnswerKey(correct = listOf("ng")), " NG ").correct)
    }

    @Test
    fun picking_everything_does_not_win_a_multiple_answer_question() {
        val key = AnswerKey(correct = listOf("a", "c"))
        assertTrue(score(ListeningEngine.MULTIPLE_CHOICE, key, "c", "a").correct)
        assertEquals(0.5, score(ListeningEngine.MULTIPLE_CHOICE, key, "a").earned)
        assertEquals(0.0, score(ListeningEngine.MULTIPLE_CHOICE, key, "a", "b", "c", "d").earned.coerceAtMost(0.0))
        assertEquals(0.0, score(ListeningEngine.MULTIPLE_CHOICE, key, "b", "d").earned)
        assertFalse(score(ListeningEngine.MULTIPLE_CHOICE, key, "a", "b", "c").correct)
    }

    @Test
    fun fillBlanksGivesCreditPerSlotAndAcceptsVariants() {
        val key = AnswerKey(slots = listOf(listOf("Tuesday", "Tues"), listOf("6", "six"), listOf("Mr. O'Brien")))
        val result = score(ListeningEngine.FILL_BLANKS, key, "tuesday", "SIX", "wrong", max = 3.0)
        assertEquals(listOf(true, true, false), result.slotCorrect)
        assertEquals(2.0, result.earned)
        assertTrue(score(ListeningEngine.FILL_BLANKS, key, " Tues ", "6", "mr obrien".replace("obrien", "o’brien")).correct)
    }

    @Test
    fun blank_and_missing_slots_score_nothing() {
        val key = AnswerKey(slots = listOf(listOf("park"), listOf("gate")))
        val result = score(ListeningEngine.FILL_BLANKS, key, "park")
        assertEquals(listOf(true, false), result.slotCorrect)
        assertEquals(0.5, result.earned)
        assertEquals(0.0, score(ListeningEngine.FILL_BLANKS, AnswerKey(slots = listOf(listOf(""))), "").earned)
    }

    @Test
    fun matchingChecksEachSlot() {
        val key = AnswerKey(slots = listOf(listOf("c"), listOf("a"), listOf("b")))
        assertEquals(1.0, score(ListeningEngine.MATCHING, key, "c", "a", "b").earned)
        assertEquals(1.0 / 3, score(ListeningEngine.MATCHING, key, "c", "b", "a").earned, 1e-9)
    }

    @Test
    fun dictationIsScoredWordByWord() {
        val key = AnswerKey(slots = listOf(listOf("The train leaves at six o'clock")))
        assertTrue(score(ListeningEngine.DICTATION, key, "the train leaves at 6 o'clock.").correct)
        val partial = score(ListeningEngine.DICTATION, key, "the train leaves")
        assertTrue(partial.earned > 0.0 && partial.earned < 1.0)
        assertEquals(0.0, score(ListeningEngine.DICTATION, key, "").earned)
    }

    @Test
    fun pointsScaleWithMaxScore() {
        assertEquals(2.0, score(ListeningEngine.MULTIPLE_CHOICE, AnswerKey(correct = listOf("a")), "a", max = 2.0).earned)
    }

    @Test
    fun malformedKeysAreRejected() {
        kotlin.runCatching { score(ListeningEngine.MULTIPLE_CHOICE, AnswerKey(), "a") }.also { assertTrue(it.isFailure) }
        kotlin.runCatching { score(ListeningEngine.FILL_BLANKS, AnswerKey(), "a") }.also { assertTrue(it.isFailure) }
    }
}
