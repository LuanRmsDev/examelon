package app.examelon.shared.scoring

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WritingScoringTest {
    private val points = listOf(listOf("traffic", "cars"), listOf("pollution", "air"))
    private val good = """
        Many cities suffer from heavy traffic, and this is a serious problem for everyone.

        Firstly, cars cause pollution. For example, the air in busy streets is often dirty. However, public transport can help.

        In conclusion, cities should invest in buses and trains because they reduce congestion and improve life for all residents.
    """.trimIndent()

    @Test fun emptyTextScoresZero() = assertEquals(0.0, WritingScoring.assess("  ", 50, 100, points).fraction)

    @Test fun aGoodTextScoresHigh() {
        val a = WritingScoring.assess(good, 50, 120, points)
        assertTrue(a.fraction > 0.85, "fraction ${a.fraction}")
        assertTrue(a.feedback.any { "covered every point" in it })
    }

    @Test fun tooShortIsPenalisedAndSaid() {
        val a = WritingScoring.assess("Traffic is bad.", 100, 150, points)
        assertTrue(a.fraction < 0.4)
        assertTrue(a.feedback.any { it.startsWith("Too short") })
    }

    @Test fun tooLongIsPenalised() {
        val long = (good + " ").repeat(5)
        assertTrue(WritingScoring.assess(long, 50, 80, points).feedback.any { it.startsWith("Too long") })
    }

    @Test fun missingPointsAreNamed() {
        val a = WritingScoring.assess("Cars are everywhere. They are noisy and big. I dislike them very much indeed.", 10, 100, points)
        assertTrue(a.feedback.any { "Missing: pollution" in it })
    }

    @Test fun countsWords() = assertEquals(4, WritingScoring.wordCount("One, two  three\nfour — "))

    @Test fun aFewSentencesForALongTaskScoreAlmostNothing() {
        // About a tenth of a 220-word essay, with linking words and a content point: it used to reach about half marks.
        val text = "In my opinion, traffic is a problem. However, buses help because they carry many people, for example to work."
        val a = WritingScoring.assess(text, 220, 260, points)
        assertTrue(a.words < 25)
        assertTrue(a.fraction < 0.1, "fraction ${a.fraction}")
        assertTrue(WritingScoring.assess("Traffic.", 220, 260, points).fraction < 0.01)
    }

    @Test fun theScaleStopsAtHalfTheMinimum() {
        val half = (good + " ").repeat(3).split(Regex("\\s+")).take(110).joinToString(" ")
        val atHalf = WritingScoring.assess(half, 220, 260, points)
        val justUnder = WritingScoring.assess(half.substringBeforeLast(" "), 220, 260, points)
        assertEquals(110, atHalf.words)
        assertTrue(atHalf.fraction > justUnder.fraction, "${atHalf.fraction} ${justUnder.fraction}")
        assertTrue(justUnder.fraction > atHalf.fraction * 0.95, "one word less only takes off its share: ${justUnder.fraction}")
    }
}
