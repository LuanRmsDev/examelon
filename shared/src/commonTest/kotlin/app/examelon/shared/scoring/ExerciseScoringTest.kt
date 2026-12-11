package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExerciseScoringTest {
    @Test fun choiceItemsScoreLikeListeningQuestions() {
        val key = AnswerKey(correct = listOf("b"))
        assertTrue(ExerciseScoring.score(ExerciseEngine.MULTIPLE_CHOICE, key, listOf("b")).correct)
        assertFalse(ExerciseScoring.score(ExerciseEngine.MULTIPLE_CHOICE, key, listOf("a")).correct)
        assertEquals(0.0, ExerciseScoring.score(ExerciseEngine.MULTIPLE_CHOICE, key, emptyList()).earned)
    }

    @Test fun trueFalseNotGiven() {
        assertTrue(ExerciseScoring.score(ExerciseEngine.TRUE_FALSE_NG, AnswerKey(correct = listOf("ng")), listOf("ng")).correct)
    }

    @Test fun aGapAcceptsAnyListedVariantIgnoringCase() {
        val key = AnswerKey(slots = listOf(listOf("has been", "'s been")))
        assertTrue(ExerciseScoring.score(ExerciseEngine.FILL_BLANKS, key, listOf("Has Been")).correct)
        assertFalse(ExerciseScoring.score(ExerciseEngine.FILL_BLANKS, key, listOf("was")).correct)
    }

    @Test fun matchingGivesAShareForEachSlot() {
        val key = AnswerKey(slots = listOf(listOf("a"), listOf("b"), listOf("c"), listOf("d")))
        val score = ExerciseScoring.score(ExerciseEngine.MATCHING, key, listOf("a", "b", "x", "x"))
        assertEquals(0.5, score.earned)
    }

    @Test fun orderingIsAllOrNothingAndAcceptsAlternativeOrders() {
        val key = AnswerKey(correct = listOf("a", "b", "c", "d"), slots = listOf(listOf("a", "b", "d", "c")))
        assertTrue(ExerciseScoring.score(ExerciseEngine.ORDERING, key, listOf("a", "b", "c", "d")).correct)
        assertTrue(ExerciseScoring.score(ExerciseEngine.ORDERING, key, listOf("A", "b", "d", "c")).correct, "an alternative order")
        val wrong = ExerciseScoring.score(ExerciseEngine.ORDERING, key, listOf("b", "a", "c", "d"))
        assertFalse(wrong.correct)
        assertEquals(0.0, wrong.earned)
        assertFalse(ExerciseScoring.score(ExerciseEngine.ORDERING, key, listOf("a", "b")).correct, "an unfinished order")
    }
}
