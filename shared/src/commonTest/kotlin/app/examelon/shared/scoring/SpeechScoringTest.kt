package app.examelon.shared.scoring

import app.examelon.shared.api.WordResult
import app.examelon.shared.api.WordStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeechScoringTest {
    private fun words(vararg s: WordStatus) = s.mapIndexed { i, st -> WordResult("w$i", st, if (st == WordStatus.WRONG || st == WordStatus.CLOSE) "x" else null) }
    private val C = WordStatus.CORRECT
    private val CL = WordStatus.CLOSE
    private val W = WordStatus.WRONG
    private val M = WordStatus.MISSED

    @Test
    fun pronunciationIsHowClearlyTheSaidWordsCameOut() {
        assertEquals(100, PronunciationScoring.score(words(C, C, C, C)))
        assertEquals(0, PronunciationScoring.score(words(W, W, W)))
        assertEquals(80, PronunciationScoring.score(words(C, C, C, C, W)))
        // a close word is worth 0.6: (1 + 0.6) / 2 = 80
        assertEquals(80, PronunciationScoring.score(words(C, CL)))
    }

    @Test
    fun missedWordsCostPronunciationOnlyAlittleAndNothingSaidScoresZero() {
        // 3 right, 1 missed: 3 / (3 + 0.5)
        assertEquals(86, PronunciationScoring.score(words(C, C, C, M)))
        assertEquals(0, PronunciationScoring.score(words(M, M, M)))
        assertEquals(0, PronunciationScoring.score(emptyList()))
    }

    @Test
    fun aSmoothSentenceAtANaturalPaceScoresFullFluency() {
        val t = SpeechTiming(speechMs = 2000, pauseCount = 0, longestPauseMs = 0)
        assertEquals(100, FluencyScoring.score(t, 2000, words(C, C, C, C)))
        assertEquals(100, FluencyScoring.score(t.copy(speechMs = 2600), 2000, words(C, C, C, C)), "up to 1.3x as long is fine")
    }

    @Test
    fun slowDeliveryAndPausesLowerFluency() {
        val slow = SpeechTiming(speechMs = 5000, pauseCount = 0, longestPauseMs = 0) // 2.5x
        assertEquals(50, FluencyScoring.score(slow, 2000, words(C, C, C, C)))
        val halting = SpeechTiming(speechMs = 2000, pauseCount = 2, longestPauseMs = 900)
        assertEquals(76, FluencyScoring.score(halting, 2000, words(C, C, C, C)))
        val stuck = SpeechTiming(speechMs = 2000, pauseCount = 3, longestPauseMs = 2000)
        assertEquals(56, FluencyScoring.score(stuck, 2000, words(C, C, C, C))) // 100 - 36 - 8
        val way = SpeechTiming(speechMs = 9000, pauseCount = 9, longestPauseMs = 3000)
        assertEquals(0, FluencyScoring.score(way, 2000, words(M, M, M, M)), "nothing said is zero however long it took")
        assertTrue(FluencyScoring.score(way, 2000, words(C, C, C, C)) in 0..52, "never above half when it was slow and halting")
    }

    @Test
    fun missingWordsScaleFluencyDownAndNothingSaidIsZero() {
        val t = SpeechTiming(2000, 0, 0)
        assertEquals(75, FluencyScoring.score(t, 2000, words(C, C, M, M))) // completeness 0.5 -> x0.75
        assertEquals(0, FluencyScoring.score(t, 2000, words(M, M)))
        assertEquals(0, FluencyScoring.score(SpeechTiming(0, 0, 0), 2000, words(C, C)))
        assertEquals(0, FluencyScoring.score(t, 2000, emptyList()))
    }

    @Test
    fun theNotesTellWhatWentWrongInPlainWords() {
        val good = FluencyScoring.notes(SpeechTiming(2000, 0, 0), 2000, words(C, C))
        assertEquals(listOf("Smooth and at a natural pace."), good)
        val notes = FluencyScoring.notes(SpeechTiming(5000, 2, 900), 2000, words(C, C, M))
        assertTrue(notes.any { "times as long" in it } && notes.any { "paused 2 times" in it } && notes.any { "One word was not said" in it })
        assertEquals(listOf("We could not hear you say the sentence."), FluencyScoring.notes(SpeechTiming(0, 0, 0), 2000, words(M)))
    }
}
