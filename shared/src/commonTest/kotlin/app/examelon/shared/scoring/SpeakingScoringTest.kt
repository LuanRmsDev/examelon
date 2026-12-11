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

    private val short = SpeechStats(durationMs = 3_000, pauseCount = 0, longestPauseMs = 0)

    @Test fun `a short answer is right when an accepted answer is in the transcript as whole words`() {
        val right = SpeakingScoring.scoreAnswer(listOf("seven", "7"), "It is seven.", short)
        assertEquals(true, right.correct)
        assertEquals(100, right.overall)
        assertEquals(listOf("seven", "7"), right.answerKey)
        assertEquals(false, SpeakingScoring.scoreAnswer(listOf("seven", "7"), "I think eight", short).correct)
        assertEquals(0, SpeakingScoring.scoreAnswer(listOf("seven"), "eight", short).overall)
    }

    @Test fun `an answer inside a longer word does not count`() {
        assertEquals(false, SpeakingScoring.scoreAnswer(listOf("pen"), "I will happen to know", short).correct)
        assertEquals(true, SpeakingScoring.scoreAnswer(listOf("a pen", "pen"), "a Pen!", short).correct)
    }

    @Test fun `silence is not an answer`() {
        assertFalse(SpeakingScoring.scoreAnswer(listOf("cold"), "", short).enoughSpeech)
        assertFalse(SpeakingScoring.scoreAnswer(listOf("cold"), "  ... ", short).enoughSpeech)
    }

    @Test fun `a built sentence is matched with the closest model`() {
        val said = "She goes to work by bus every day"
        val sentence = SpeechStats(durationMs = 4_000, pauseCount = 0, longestPauseMs = 0)
        val score = SpeakingScoring.scoreSentenceBuild(listOf("Every day she goes to work by bus", "She goes to work by bus every day"), said, sentence)
        assertTrue(score.overall >= 90, "was ${score.overall}")
        assertEquals(listOf("She goes to work by bus every day"), score.answerKey)
        val wrong = SpeakingScoring.scoreSentenceBuild(listOf("She goes to work by bus every day"), "bus every day she work goes to by", sentence)
        assertTrue(wrong.overall < score.overall)
    }

    private val ideas = listOf(
        "The festival is in July :: july",
        "It is held in the old town :: old town|old city",
        "Entry is free :: free|no charge",
    )

    @Test fun `a re-tell is scored by the key ideas covered`() {
        val full = SpeakingScoring.scoreRetell(ideas, "The festival takes place in July in the old town and entry is free for everyone", SpeechStats(8_000, 0, 0))
        assertEquals(100, criterion(full, "content"))
        assertTrue(full.answerKey.isEmpty())
        val partial = SpeakingScoring.scoreRetell(ideas, "There is a big festival in July every single year", SpeechStats(8_000, 0, 0))
        assertEquals(33, criterion(partial, "content"))
        assertEquals(listOf("It is held in the old town", "Entry is free"), partial.answerKey)
        assertTrue(partial.overall < full.overall)
    }

    @Test fun `a re-tell with almost no words is not judged`() {
        assertFalse(SpeakingScoring.scoreRetell(ideas, "festival july", short).enoughSpeech)
    }

    @Test fun `ideas without keywords fall back to their own words`() {
        assertEquals("plain idea" to listOf("plain idea"), SpeakingScoring.parseIdea("plain idea"))
        assertEquals("a" to listOf("b", "c"), SpeakingScoring.parseIdea("a :: b | c"))
    }
}
