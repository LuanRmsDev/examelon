package app.examelon.shared.exam.cambridge

import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CambridgeC1AdvancedTest {
    private fun at(level: Cefr, through: Double = 0.0) = SkillEstimate(level.start + (level.width * through).toInt(), level)

    private fun all(level: Cefr, through: Double = 0.0) =
        mapOf("reading" to at(level, through), "writing" to at(level, through), "listening" to at(level, through), "fluency" to at(level, through))

    @Test
    fun theProfileIsSoundAndHasTheRealSizes() {
        val p = CambridgeC1Advanced.profile
        assertEquals(emptyList(), p.problems())
        assertEquals(listOf("reading", "writing", "listening", "speaking"), p.sections.map { it.skill })
        assertEquals(listOf(90 * 60, 90 * 60, 40 * 60, 15 * 60), p.sections.map { it.seconds })
        assertEquals(56, p.sections[0].items)
        assertEquals(listOf(8, 8, 8, 6, 6, 4, 6, 10), p.sections[0].tasks.map { it.items })
        assertEquals(30, p.sections[2].items)
        assertEquals(2, p.sections[2].audioPlays, "each recording plays twice")
    }

    @Test
    fun gradesFollowCambridgesTableAtEveryEdge() {
        assertEquals("Grade A" to Cefr.C2, CambridgeC1Advanced.grade(210))
        assertEquals("Grade A" to Cefr.C2, CambridgeC1Advanced.grade(200))
        assertEquals("Grade B" to Cefr.C1, CambridgeC1Advanced.grade(199))
        assertEquals("Grade B" to Cefr.C1, CambridgeC1Advanced.grade(193))
        assertEquals("Grade C" to Cefr.C1, CambridgeC1Advanced.grade(192))
        assertEquals("Grade C" to Cefr.C1, CambridgeC1Advanced.grade(180))
        assertEquals("Level B2" to Cefr.B2, CambridgeC1Advanced.grade(179))
        assertEquals("Level B2" to Cefr.B2, CambridgeC1Advanced.grade(160))
        assertEquals("Below B2" to null, CambridgeC1Advanced.grade(159))
        assertEquals("Below B2" to null, CambridgeC1Advanced.grade(100))
    }

    @Test
    fun aLevelStartsWhereItStartsOnTheScaleAndRisesThroughIt() {
        assertEquals(160, CambridgeC1Advanced.scaleScore(at(Cefr.B2)))
        assertEquals(180, CambridgeC1Advanced.scaleScore(at(Cefr.C1)))
        assertEquals(200, CambridgeC1Advanced.scaleScore(at(Cefr.C2)))
        val low = CambridgeC1Advanced.scaleScore(at(Cefr.B2, 0.0))
        val mid = CambridgeC1Advanced.scaleScore(at(Cefr.B2, 0.5))
        val high = CambridgeC1Advanced.scaleScore(at(Cefr.B2, 0.99))
        assertTrue(low < mid && mid < high && high <= 180, "$low $mid $high")
        assertEquals(210, CambridgeC1Advanced.scaleScore(SkillEstimate(100, Cefr.C2)))
    }

    @Test
    fun aWeakResultIsBelowB2AndHasNoLevel() {
        val r = assertNotNull(CambridgeC1Advanced.result(all(Cefr.B1, 0.5)))
        assertTrue(r.overall.best < CambridgeC1Advanced.PASS)
        assertEquals("Below B2", r.overall.grade)
        assertNull(r.overall.cefr)
        assertEquals("Below 160", r.overall.bestText)
        assertEquals("Below 160", r.overall.highText)
    }

    @Test
    fun aScoreJustAboveTheLineShowsALowEndBelowIt() {
        val r = assertNotNull(CambridgeC1Advanced.result(all(Cefr.B2, 0.0)))
        assertEquals(160, r.overall.best)
        assertEquals("160", r.overall.bestText)
        assertEquals("Below 160", r.overall.lowText)
        assertEquals("163", r.overall.highText)
    }

    @Test
    fun theLowEndNeverLeavesTheScale() {
        val r = assertNotNull(CambridgeC1Advanced.result(all(Cefr.A1, 0.0)))
        assertEquals(100, r.components.getValue("reading").low)
        assertEquals(100, r.overall.low)
    }

    @Test
    fun speakingIsTheMeanOfItsMeasures() {
        val mixed = all(Cefr.B2) - "fluency" + mapOf("fluency" to at(Cefr.C1, 0.0), "pronunciation" to at(Cefr.B1, 0.0))
        // Mean of 68 and 34 is 51, which is the start of B2: 160.
        assertEquals(160, assertNotNull(CambridgeC1Advanced.result(mixed)).components.getValue("speaking").best)
    }

    @Test
    fun theOverallScoreIsTheAverageOfTheFiveComponents() {
        // Use of English follows reading when it was not measured apart, so reading counts twice.
        val r = assertNotNull(CambridgeC1Advanced.result(all(Cefr.B2) + ("reading" to at(Cefr.C1))))
        assertEquals(listOf("reading", "use_of_english", "writing", "listening", "speaking"), r.components.keys.toList())
        assertEquals(180, r.components.getValue("use_of_english").best)
        assertEquals((180 + 180 + 160 + 160 + 160) / 5, r.overall.best)
        assertEquals("Level B2", r.overall.grade)
        val separate = assertNotNull(CambridgeC1Advanced.result(all(Cefr.B2) + mapOf("reading" to at(Cefr.C1), "use_of_english" to at(Cefr.B2))))
        assertEquals(160, separate.components.getValue("use_of_english").best)
        assertTrue(r.overall.low < r.overall.best && r.overall.best < r.overall.high)
    }

    @Test
    fun theRangeStaysOnTheScale() {
        val top = assertNotNull(CambridgeC1Advanced.result(all(Cefr.C2, 0.99)))
        assertEquals(210, top.overall.high)
        assertEquals("Grade A", top.overall.grade)
    }

    @Test
    fun noReportWithoutEveryPaper() {
        val full = all(Cefr.B2)
        for (missing in listOf("reading", "writing", "listening", "fluency")) {
            assertNull(CambridgeC1Advanced.result(full - missing), "without $missing")
        }
    }

    @Test
    fun itsTestsDoNotCountTowardTheLevelBecauseItReportsNothingBelowB2() {
        assertTrue(!CambridgeC1Advanced.profile.countsTowardLevel)
    }
}
