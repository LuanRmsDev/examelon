package app.examelon.shared.scoring

import app.examelon.shared.api.Rating
import app.examelon.shared.api.WordStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class RepeatScoringTest {
    private val ref = "She'll be all right, I think."

    @Test
    fun identicalIgnoringCaseAndPunctuationIsPerfect() {
        val r = RepeatScoring.score(ref, "she'll be all right i think")
        assertEquals(100, r.score)
        assertEquals(Rating.EXCELLENT, r.rating)
        assertEquals(0, r.extraWords)
        assertEquals(true, r.words.all { it.status == WordStatus.CORRECT })
    }

    @Test
    fun curlyApostropheAndNumberWordsMatch() {
        assertEquals(100, RepeatScoring.score("It's 6 o'clock now", "It’s six o'clock now").score)
    }

    @Test
    fun missedWordLowersScoreAndIsFlagged() {
        val r = RepeatScoring.score(ref, "she'll be all I think")
        assertEquals(83, r.score)
        assertEquals(WordStatus.MISSED, r.words.single { it.word == "right" }.status)
        assertEquals(Rating.GOOD, r.rating)
    }

    @Test
    fun wrongWordIsReportedWithWhatWasHeard() {
        val r = RepeatScoring.score("The weather is lovely today", "The weather is rainy today")
        val w = r.words.single { it.status == WordStatus.WRONG }
        assertEquals("lovely", w.word)
        assertEquals("rainy", w.heard)
        assertEquals(80, r.score)
    }

    @Test
    fun nearMissGetsHalfCredit() {
        val r = RepeatScoring.score("I like the colour", "I like the color")
        assertEquals(WordStatus.CLOSE, r.words.last().status)
        assertEquals(88, r.score)
    }

    @Test
    fun extraWordsCostLess() {
        val r = RepeatScoring.score("see you tomorrow", "well see you tomorrow")
        assertEquals(1, r.extraWords)
        assertEquals(83, r.score)
    }

    @Test
    fun silenceScoresZero() {
        val r = RepeatScoring.score(ref, "   ")
        assertEquals(0, r.score)
        assertEquals(Rating.RETRY, r.rating)
        assertEquals(true, r.words.all { it.status == WordStatus.MISSED })
    }

    @Test
    fun unrelatedSpeechIsRetry() {
        assertEquals(Rating.RETRY, RepeatScoring.score(ref, "completely different sentence here now").rating)
    }
}
