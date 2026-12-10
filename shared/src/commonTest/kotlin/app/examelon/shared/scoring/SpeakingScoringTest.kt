package app.examelon.shared.scoring

import app.examelon.shared.api.SpeechStats
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpeakingScoringTest {
    private val calm = SpeechStats(durationMs = 30_000, pauseCount = 0, longestPauseMs = 0)

    private fun criterion(score: SpeakingScore, key: String) = score.criteria.first { it.key == key }.score

    private val goodTalk = "I think living in a big city has many advantages because there are more jobs, better hospitals " +
        "and a wide range of cultural activities, although the traffic and the cost of housing can be difficult for families"

    @Test fun `a topic answer with enough varied words scores well`() {
        val score = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(20_000, 1, 800), targetSeconds = 20)
        assertTrue(score.enoughSpeech)
        assertTrue(score.overall >= 70, "was ${score.overall}")
        assertEquals(setOf("fluency", "vocabulary", "amount"), score.criteria.map { it.key }.toSet())
    }

    @Test fun `fewer than five words is not enough to judge`() {
        val score = SpeakingScoring.scoreTopic("um I think so", calm, 45)
        assertFalse(score.enoughSpeech)
        assertTrue(score.criteria.isEmpty())
    }

    @Test fun `an empty transcript is not enough for read aloud either`() {
        assertFalse(SpeakingScoring.scoreReadAloud("The cat sat on the mat.", "   ", calm).enoughSpeech)
    }

    @Test fun `very slow speech lowers fluency`() {
        val slow = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(120_000, 0, 0), 20)
        val normal = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(20_000, 0, 0), 20)
        assertTrue(criterion(slow, "fluency") < criterion(normal, "fluency"))
    }

    @Test fun `very fast speech lowers fluency`() {
        val fast = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(8_000, 0, 0), 20)
        val normal = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(20_000, 0, 0), 20)
        assertTrue(criterion(fast, "fluency") < criterion(normal, "fluency"))
    }

    @Test fun `many and long pauses lower fluency`() {
        val smooth = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(20_000, 0, 0), 20)
        val halting = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(20_000, 6, 4_000), 20)
        assertTrue(criterion(halting, "fluency") < criterion(smooth, "fluency") - 20)
    }

    @Test fun `repeating the same words lowers vocabulary range`() {
        val repeated = "good good good good good good good good good good good good"
        val score = SpeakingScoring.scoreTopic(repeated, calm, 20)
        assertTrue(criterion(score, "vocabulary") < 20)
    }

    @Test fun `saying less than asked lowers the amount`() {
        val short = SpeakingScoring.scoreTopic("I like living in my city very much", calm, 60)
        assertTrue(criterion(short, "amount") < 50)
    }

    @Test fun `scores stay between 0 and 100`() {
        val score = SpeakingScoring.scoreTopic(goodTalk, SpeechStats(1, 100, 99_999), 1)
        assertTrue(score.overall in 0..100)
        assertTrue(score.criteria.all { it.score in 0..100 })
    }

    @Test fun `read aloud counts missed and extra words`() {
        val reference = "The museum opens at nine o'clock every morning"
        val exact = SpeakingScoring.scoreReadAloud(reference, "the museum opens at nine o'clock every morning", SpeechStats(4_000, 0, 0))
        val sloppy = SpeakingScoring.scoreReadAloud(reference, "the museum at nine every very early morning", SpeechStats(4_000, 0, 0))
        assertEquals(100, criterion(exact, "accuracy"))
        assertTrue(criterion(sloppy, "accuracy") < 100)
        assertTrue(sloppy.extraWords >= 1)
        assertEquals(8, sloppy.words.size)
        assertTrue(exact.overall > sloppy.overall)
    }

    @Test fun `words per minute follow the duration`() {
        assertEquals(120, SpeakingScoring.wordsPerMinute(60, 30_000))
        assertEquals(0, SpeakingScoring.wordsPerMinute(10, 0))
    }

    @Test fun `levels follow the bands`() {
        assertEquals("A2", SpeakingScoring.levelFor(10))
        assertEquals("B1", SpeakingScoring.levelFor(30))
        assertEquals("B2", SpeakingScoring.levelFor(50))
        assertEquals("C1", SpeakingScoring.levelFor(70))
        assertEquals("C2", SpeakingScoring.levelFor(95))
    }

    @Test fun `the same input always gives the same score`() {
        assertEquals(
            SpeakingScoring.scoreTopic(goodTalk, calm, 30),
            SpeakingScoring.scoreTopic(goodTalk, calm, 30),
        )
    }
}
