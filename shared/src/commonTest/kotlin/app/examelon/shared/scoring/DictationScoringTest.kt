package app.examelon.shared.scoring

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DictationScoringTest {
    private val sentence = "The train to Bristol leaves at six."

    @Test fun anExactAnswerIgnoringCaseAndPunctuationIsPerfect() {
        val a = DictationScoring.assess(sentence, "the train to bristol leaves at six")
        assertEquals(1.0, a.fraction)
        assertTrue(a.feedback.single().startsWith("Perfect"))
    }

    @Test fun aMissingWordCostsAndIsNamed() {
        val a = DictationScoring.assess(sentence, "The train to Bristol leaves six.")
        assertTrue(a.fraction < 1.0 && a.fraction > 0.7)
        assertTrue(a.feedback.any { "Missing: at" in it })
    }

    @Test fun aSpellingSlipEarnsHalfAWord() {
        val a = DictationScoring.assess(sentence, "The train to Bristoll leaves at six.")
        assertTrue(a.feedback.any { "Check the spelling" in it })
        assertTrue(a.fraction in 0.9..0.95)
    }

    @Test fun nothingTypedScoresZero() = assertEquals(0.0, DictationScoring.assess(sentence, "  ").fraction)

    @Test fun anotherAcceptedTextCounts() =
        assertEquals(1.0, DictationScoring.assess(sentence, "The train to Bristol leaves at 6.", listOf("The train to Bristol leaves at 6.")).fraction)
}
