package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.exercise.ExerciseAnswers
import kotlin.test.Test
import kotlin.test.assertEquals

class SelectWordsAndPairsScoringTest {
    private val wrongWords = AnswerKey(correct = listOf("3", "9", "14"))

    private fun select(vararg at: Int) = ExerciseScoring.score(ExerciseEngine.SELECT_WORDS, wrongWords, at.map { it.toString() }, 3.0).earned

    @Test
    fun eachRightWordEarnsAPointAndEachWrongOneCostsAPointNeverBelowZero() {
        assertEquals(3.0, select(3, 9, 14))
        assertEquals(2.0, select(3, 9))
        assertEquals(1.0, select(3, 9, 5), "two right, one wrong")
        assertEquals(0.0, select(3, 5, 6), "one right, two wrong: floored at 0")
        assertEquals(0.0, select())
        assertEquals(0.0, select(0, 1, 2, 4))
        assertEquals(2.0, select(3, 3, 9), "a position tapped twice counts once")
    }

    @Test
    fun tappingAWordAgainTakesItAwayAndTheAnswerStaysInTextOrder() {
        var answer = emptyList<String>()
        answer = ExerciseAnswers.toggleWord(answer, 12)
        answer = ExerciseAnswers.toggleWord(answer, 2)
        assertEquals(listOf("2", "12"), answer)
        answer = ExerciseAnswers.toggleWord(answer, 12)
        assertEquals(listOf("2"), answer)
        val item = ExerciseItem("i", ExerciseEngine.SELECT_WORDS, "The bus leaves at noon.")
        assertEquals(listOf("2", "4"), ExerciseAnswers.choose(item, listOf("2"), "4"), "a choice on this engine toggles, whatever selectCount says")
        assertEquals(listOf("2"), ExerciseAnswers.choose(item, listOf("2"), "not a number"))
    }

    @Test
    fun theSelectedWordsReadAsWordsInTheReview() {
        val item = ExerciseItem("i", ExerciseEngine.SELECT_WORDS, "The bus leaves at noon, every day.")
        assertEquals("leaves, noon,", ExerciseAnswers.describe(item, listOf("4", "2", "99")))
        assertEquals("bus", ExerciseAnswers.describeKey(item, AnswerKey(correct = listOf("1"))))
    }

    private val order = AnswerKey(correct = listOf("a", "b", "c", "d", "e"))

    private fun reorder(vararg ids: String, max: Double = 4.0) = ExerciseScoring.score(ExerciseEngine.ORDERING, order, ids.toList(), max)

    @Test
    fun anOrderingItemWorthMoreThanOnePointScoresEachAdjacentPair() {
        assertEquals(4.0, reorder("a", "b", "c", "d", "e").earned)
        assertEquals(3.0, reorder("b", "c", "d", "e", "a").earned, "b-c, c-d, d-e")
        assertEquals(2.0, reorder("a", "b", "d", "e", "c").earned, "a-b, d-e")
        assertEquals(0.0, reorder("e", "d", "c", "b", "a").earned, "every pair reversed")
        assertEquals(0.0, reorder().earned)
        assertEquals(false, reorder("b", "c", "d", "e", "a").slotCorrect.single(), "only the whole order is right")
    }

    @Test
    fun anOrderingItemWorthOnePointStaysAllOrNothing() {
        assertEquals(0.0, reorder("b", "c", "d", "e", "a", max = 1.0).earned)
        assertEquals(1.0, reorder("a", "b", "c", "d", "e", max = 1.0).earned)
    }

    @Test
    fun pairScoringTakesTheBestAcceptedOrder() {
        val key = AnswerKey(correct = listOf("a", "b", "c"), slots = listOf(listOf("b", "a", "c")))
        assertEquals(2.0, ExerciseScoring.score(ExerciseEngine.ORDERING, key, listOf("b", "a", "c"), 2.0).earned)
        assertEquals(1.0, ExerciseScoring.score(ExerciseEngine.ORDERING, key, listOf("c", "a", "b"), 2.0).earned, "a-b from the main order")
    }
}
