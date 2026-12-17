package app.examelon.shared.exam.toeic

import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToeicLrTest {
    private fun at(level: Cefr, through: Double = 0.0) = SkillEstimate(level.start + (level.width * through).toInt(), level)

    @Test
    fun theProfileIsSoundAndHasTheRealSizes() {
        assertEquals(emptyList(), ToeicLr.profile.problems())
        assertEquals(listOf(100, 100), ToeicLr.profile.sections.map { it.items })
        assertEquals(listOf(45 * 60, 75 * 60), ToeicLr.profile.sections.map { it.seconds })
        assertEquals(listOf(6, 25, 39, 30), ToeicLr.profile.sections[0].tasks.map { it.items })
        assertEquals(listOf(30, 16, 29, 25), ToeicLr.profile.sections[1].tasks.map { it.items })
        assertEquals(1, ToeicLr.profile.sections[0].audioPlays, "each recording plays once")
    }

    @Test
    fun aLevelStartsAtTheMinimumEtsRecommendsForIt() {
        assertEquals(400, ToeicLr.sectionScore("listening", at(Cefr.B2)))
        assertEquals(385, ToeicLr.sectionScore("reading", at(Cefr.B2)))
        assertEquals(275, ToeicLr.sectionScore("listening", at(Cefr.B1)))
        assertEquals(455, ToeicLr.sectionScore("reading", at(Cefr.C1)))
    }

    @Test
    fun aScoreRisesThroughItsLevelAndNeverReachesTheNextMinimumBeforeItsBand() {
        val low = ToeicLr.sectionScore("listening", at(Cefr.B1, 0.0))
        val mid = ToeicLr.sectionScore("listening", at(Cefr.B1, 0.5))
        val high = ToeicLr.sectionScore("listening", at(Cefr.B1, 0.99))
        assertTrue(low < mid && mid < high && high <= 400, "$low $mid $high")
        assertEquals(0, mid % 5, "TOEIC reports in steps of five")
        assertEquals(495, ToeicLr.sectionScore("reading", at(Cefr.C2)))
    }

    @Test
    fun theTotalIsTheSumAndItsLevelComesFromTheSummedMinimums() {
        val r = assertNotNull(ToeicLr.result(mapOf("listening" to at(Cefr.B2), "reading" to at(Cefr.B2))))
        assertEquals(785, r.total.best)
        assertEquals(Cefr.B2, r.total.cefr)
        assertEquals(Cefr.B2, r.listening.cefr)
        assertTrue(r.total.low < r.total.best && r.total.best < r.total.high)
        assertEquals(Cefr.A2, ToeicLr.totalCefr(300))
        assertEquals(Cefr.C1, ToeicLr.totalCefr(990))
        assertEquals(Cefr.A1, ToeicLr.totalCefr(60))
    }

    @Test
    fun noReportWithoutBothSections() {
        assertNull(ToeicLr.result(mapOf("listening" to at(Cefr.B2))))
        assertNull(ToeicLr.result(mapOf("reading" to at(Cefr.B2))))
    }

    @Test
    fun itsTestsDoNotCountTowardTheLevelBecauseItStopsAtC1() {
        assertTrue(!ToeicLr.profile.countsTowardLevel)
    }
}
