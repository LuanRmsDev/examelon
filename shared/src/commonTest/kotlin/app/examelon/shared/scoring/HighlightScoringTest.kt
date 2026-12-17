package app.examelon.shared.scoring

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HighlightScoringTest {
    private val key = AnswerKey(slots = listOf(listOf("because the bridge was closed for repairs", "the bridge was closed")))

    private fun earned(selection: String) = HighlightScoring.score(key, listOf(selection)).earned

    @Test
    fun theExactSpanGetsFullMarksWhateverTheCaseAndPunctuation() {
        assertEquals(1.0, earned("because the bridge was closed for repairs"))
        assertEquals(1.0, earned("Because the bridge was closed for repairs."))
    }

    @Test
    fun anAcceptedShorterSpanAlsoGetsFullMarks() {
        assertEquals(1.0, earned("the bridge was closed"))
    }

    @Test
    fun aCloseSelectionGetsHalfAndAFarOneNothing() {
        // Shares most words with the shorter accepted span but adds several.
        assertEquals(0.5, earned("the old bridge in town was closed last week"))
        assertEquals(0.0, earned("the town council met on Monday"))
    }

    @Test
    fun nothingSelectedScoresNothing() {
        assertEquals(0.0, earned(""))
        assertEquals(0.0, HighlightScoring.score(key, emptyList()).earned)
    }

    @Test
    fun maxScoreScalesTheMarks() {
        assertEquals(2.0, HighlightScoring.score(key, listOf("the bridge was closed"), 2.0).earned)
        assertEquals(1.0, HighlightScoring.score(key, listOf("the old bridge in town was closed last week"), 2.0).earned)
    }

    @Test
    fun overlapCountsRepeatedWordsOnlyAsOftenAsTheyAppear() {
        assertEquals(1.0, HighlightScoring.overlap(listOf("a", "b"), listOf("a", "b")))
        assertEquals(0.0, HighlightScoring.overlap(listOf("a"), emptyList()))
        // "the the the" against "the bridge": one shared word; precision 1/3, recall 1/2.
        assertEquals(0.4, HighlightScoring.overlap(listOf("the", "bridge"), listOf("the", "the", "the")), 1e-9)
    }

    @Test
    fun aKeyWithoutSpansIsRefused() {
        assertFailsWith<IllegalArgumentException> { HighlightScoring.score(AnswerKey(), listOf("x")) }
    }

    @Test
    fun exerciseScoringRoutesHighlightHere() {
        assertEquals(1.0, ExerciseScoring.score(ExerciseEngine.HIGHLIGHT, key, listOf("the bridge was closed")).earned)
    }
}
