package app.examelon.shared.exam.ielts

import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IeltsAcademicTest {
    private fun at(level: Cefr, through: Double = 0.0) = SkillEstimate(level.start + (level.width * through).toInt(), level)

    @Test
    fun theProfileIsSoundAndHasTheRealSizes() {
        assertEquals(emptyList(), IeltsAcademic.profile.problems())
        assertEquals(listOf("listening", "reading", "writing", "speaking"), IeltsAcademic.profile.sections.map { it.skill })
        assertEquals(listOf(40, 40, 2), IeltsAcademic.profile.sections.take(3).map { it.items })
        assertEquals(listOf(30 * 60, 60 * 60, 60 * 60), IeltsAcademic.profile.sections.take(3).map { it.seconds })
        assertEquals(listOf(13, 13, 14), IeltsAcademic.profile.sections[1].tasks.map { it.items })
        assertEquals(1, IeltsAcademic.profile.sections[0].audioPlays, "the recording plays once")
    }

    @Test
    fun aLevelStartsAtItsLowestBandAndRisesThroughIt() {
        assertEquals(5.5, IeltsAcademic.band(at(Cefr.B2, 0.0)).value)
        assertEquals(6.0, IeltsAcademic.band(at(Cefr.B2, 0.5)).value)
        assertEquals(6.5, IeltsAcademic.band(at(Cefr.B2, 0.99)).value)
        assertEquals(4.0, IeltsAcademic.band(at(Cefr.B1, 0.0)).value)
        assertEquals(7.0, IeltsAcademic.band(at(Cefr.C1, 0.0)).value)
        assertEquals(8.5, IeltsAcademic.band(at(Cefr.C2, 0.0)).value)
        assertTrue(IeltsAcademic.band(at(Cefr.A1, 0.99)).value <= 2.5)
    }

    @Test
    fun aBandIsAlignedToTheCefrLevelIeltsPublishes() {
        assertEquals(Cefr.A2, IeltsAcademic.bandCefr(3.5))
        assertEquals(Cefr.B1, IeltsAcademic.bandCefr(4.0))
        assertEquals(Cefr.B1, IeltsAcademic.bandCefr(5.0))
        assertEquals(Cefr.B2, IeltsAcademic.bandCefr(5.5))
        assertEquals(Cefr.B2, IeltsAcademic.bandCefr(6.5))
        assertEquals(Cefr.C1, IeltsAcademic.bandCefr(7.0))
        assertEquals(Cefr.C1, IeltsAcademic.bandCefr(8.0), "8.0 is borderline and stays C1")
        assertEquals(Cefr.C2, IeltsAcademic.bandCefr(8.5))
        assertEquals("6.0", IeltsAcademic.Band(6.0).toString())
        assertEquals("6.5", IeltsAcademic.Band(6.5).toString())
    }

    @Test
    fun theOverallBandIsTheMeanOfTheFourRoundedToAHalf() {
        val r = assertNotNull(
            IeltsAcademic.result(
                mapOf("listening" to at(Cefr.B2, 0.0), "reading" to at(Cefr.B2, 0.5), "writing" to at(Cefr.B1, 0.99), "speaking" to at(Cefr.C1, 0.0)),
            ),
        )
        // 5.5, 6.0, 5.0 and 7.0: the mean is 5.875, which IELTS rounds to 6.0.
        assertEquals(listOf(5.5, 6.0, 5.0, 7.0), listOf("listening", "reading", "writing", "speaking").map { r.sections.getValue(it).best.value })
        assertEquals(6.0, r.overall.best.value)
        assertEquals(5.5, r.overall.low.value)
        assertEquals(6.5, r.overall.high.value)
    }

    /** An estimate that lands on exactly [band]. */
    private fun estimateFor(band: Double): SkillEstimate = Cefr.entries.flatMap { l -> (l.start until l.start + l.width).map { SkillEstimate(it, l) } }
        .first { IeltsAcademic.band(it).value == band }

    private fun overall(vararg bands: Double): Double {
        val estimates = bands.map(::estimateFor)
        val skills = listOf("listening", "reading", "writing", "speaking").zip(estimates).toMap()
        return assertNotNull(IeltsAcademic.result(skills)).overall.best.value
    }

    @Test
    fun roundingFollowsTheIeltsRule() {
        assertEquals(6.5, overall(6.5, 6.5, 6.5, 6.0), "a mean of 6.375 rounds to 6.5")
        assertEquals(6.0, overall(6.0, 6.0, 6.0, 6.5), "a mean of 6.125 rounds down to 6.0")
        assertEquals(6.5, overall(6.5, 6.5, 6.5, 7.0), "a mean of 6.625 rounds to 6.5")
        assertEquals(7.0, overall(6.5, 7.0, 7.0, 7.0), "a mean of 6.875 rounds up to 7.0")
    }

    @Test
    fun aMissingSectionGivesNoReport() {
        assertNull(IeltsAcademic.result(mapOf("listening" to at(Cefr.B2), "reading" to at(Cefr.B2), "writing" to at(Cefr.B2))))
    }

    @Test
    fun speakingComesFromPronunciationAndFluency() {
        val r = assertNotNull(
            IeltsAcademic.result(mapOf("listening" to at(Cefr.B2), "reading" to at(Cefr.B2), "writing" to at(Cefr.B2), "pronunciation" to at(Cefr.B2), "fluency" to at(Cefr.B2))),
        )
        assertEquals(Cefr.B2, r.sections.getValue("speaking").best.cefr)
    }

    @Test
    fun itsTestsCountTowardTheLevelBecauseItCoversA1ToC2() {
        assertTrue(IeltsAcademic.profile.countsTowardLevel)
    }
}
