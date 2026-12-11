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
}
