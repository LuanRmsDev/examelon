package app.examelon.shared.exam.toefl

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToeflIbtTest {
    private fun est(score: Int) = SkillEstimate(score, Cefr.from(score))

    @Test
    fun theProfileIsSound() {
        assertEquals(emptyList(), ToeflIbt.profile.problems())
    }

    @Test
    fun theProfileMatchesTheFormatInTheExamsReference() {
        val p = ToeflIbt.profile
        assertEquals(listOf("reading", "listening", "writing", "speaking"), p.sections.map { it.skill })
        assertEquals(listOf(30 * 60, 29 * 60, 23 * 60, 8 * 60), p.sections.map { it.seconds })
        assertEquals(listOf(50, 47, 12, 11), p.sections.map { it.items })
        assertEquals(listOf(true, true, false, false), p.sections.map { it.adaptive })
        assertEquals(1, p.sections.first { it.skill == "listening" }.audioPlays)
    }

    @Test
    fun aProfileWithoutTasksOrTimeIsRefused() {
        val bad = ExamProfile("x", "X", "2026-12", listOf(ExamSection("reading", "Reading", 0, emptyList())))
        assertEquals(2, bad.problems().size)
    }

    @Test
    fun theBandsLineUpWithCefrTheWayEtsPublishesThem() {
        assertEquals(Cefr.A1, ToeflIbt.bandCefr(1.0))
        assertEquals(Cefr.A1, ToeflIbt.bandCefr(1.5))
        assertEquals(Cefr.A2, ToeflIbt.bandCefr(2.0))
        assertEquals(Cefr.B1, ToeflIbt.bandCefr(3.5))
        assertEquals(Cefr.B2, ToeflIbt.bandCefr(4.0))
        assertEquals(Cefr.B2, ToeflIbt.bandCefr(4.5))
        assertEquals(Cefr.C1, ToeflIbt.bandCefr(5.0))
        assertEquals(Cefr.C1, ToeflIbt.bandCefr(5.5))
        assertEquals(Cefr.C2, ToeflIbt.bandCefr(6.0))
    }

    @Test
    fun aLevelGivesItsWholeBandInTheLowerHalfAndTheHalfBandAboveInTheUpperHalf() {
        // B2 is 51 to 67 on the internal scale.
        assertEquals("4.0", ToeflIbt.band(est(51)).toString())
        assertEquals("4.0", ToeflIbt.band(est(58)).toString())
        assertEquals("4.0", ToeflIbt.band(est(59)).toString())
        assertEquals("4.5", ToeflIbt.band(est(60)).toString())
        assertEquals("4.5", ToeflIbt.band(est(67)).toString())
        assertEquals("6.0", ToeflIbt.band(est(100)).toString())
        assertEquals("1.0", ToeflIbt.band(est(0)).toString())
    }

    @Test
    fun theEstimateIsARangeOfHalfABandEitherSideKeptInsideTheScale() {
        val mid = ToeflIbt.estimate(ToeflIbt.Band(4.5))
        assertEquals("4.0", mid.low.toString())
        assertEquals("5.0", mid.high.toString())
        assertEquals("1.0", ToeflIbt.estimate(ToeflIbt.Band(1.0)).low.toString())
        assertEquals("6.0", ToeflIbt.estimate(ToeflIbt.Band(6.0)).high.toString())
    }

    @Test
    fun theOverallBandIsTheMeanOfTheFourSectionsRoundedToTheNearestHalf() {
        // reading 4.0, listening 4.5, writing 4.0, speaking (mean of 59 and 63 is 61: 4.5): mean 4.25 rounds to 4.5.
        val r = ToeflIbt.result(
            mapOf("reading" to est(55), "listening" to est(60), "writing" to est(52), "pronunciation" to est(59), "fluency" to est(63)),
        )!!
        assertEquals("4.0", r.sections.getValue("reading").best.toString())
        assertEquals("4.5", r.sections.getValue("listening").best.toString())
        assertEquals("4.5", r.sections.getValue("speaking").best.toString())
        assertEquals("4.5", r.overall.best.toString())
    }

    @Test
    fun aMissingSectionGivesNoReport() {
        assertNull(ToeflIbt.result(mapOf("reading" to est(55), "listening" to est(55), "writing" to est(55))))
    }

    @Test
    fun theEstimateAlwaysStaysBetweenOneAndSix() {
        for (score in 0..100) {
            val e = ToeflIbt.estimate(ToeflIbt.band(est(score)))
            assertTrue(e.low.value >= 1.0 && e.high.value <= 6.0 && e.low.value <= e.best.value && e.best.value <= e.high.value)
        }
    }

    @Test
    fun itsTestsCountTowardTheLevelBecauseItCoversA1ToC2() {
        assertTrue(ToeflIbt.profile.countsTowardLevel)
    }
}
