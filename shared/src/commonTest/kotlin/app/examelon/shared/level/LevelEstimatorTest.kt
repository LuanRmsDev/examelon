package app.examelon.shared.level

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LevelEstimatorTest {
    private fun at(level: Cefr, earned: Int, of: Int) = Evidence(level, earned.toDouble(), of.toDouble())

    private fun ladder(a2: Int, b1: Int, b2: Int, c1: Int, of: Int = 3) =
        listOf(at(Cefr.A2, a2, of), at(Cefr.B1, b1, of), at(Cefr.B2, b2, of), at(Cefr.C1, c1, of))

    @Test
    fun bandsCoverTheScaleWithoutGaps() {
        assertEquals(Cefr.A1, Cefr.from(0))
        assertEquals(Cefr.A1, Cefr.from(16))
        assertEquals(Cefr.A2, Cefr.from(17))
        assertEquals(Cefr.B2, Cefr.from(60))
        assertEquals(Cefr.C2, Cefr.from(100))
        assertEquals(101, Cefr.C2.endExclusive)
        Cefr.entries.zipWithNext { a, b -> assertEquals(a.endExclusive, b.start) }
    }

    @Test
    fun noEvidenceMeansNoEstimate() {
        assertNull(LevelEstimator.estimateSkill(emptyList()))
        assertNull(LevelEstimator.estimateSkill(listOf(at(Cefr.B1, 0, 0))))
    }

    @Test
    fun aLearnerWhoMastersTheLadderUpToB2IsB2() {
        val e = LevelEstimator.estimateSkill(ladder(3, 3, 2, 0))!!
        assertEquals(Cefr.B2, e.cefr)
    }

    @Test
    fun doingWellOnTheNextLevelRaisesTheScoreInsideTheBand() {
        val weak = LevelEstimator.estimateSkill(ladder(3, 3, 2, 0))!!
        val strong = LevelEstimator.estimateSkill(ladder(3, 3, 2, 1))!!
        assertTrue(strong.score > weak.score)
        assertEquals(weak.cefr, strong.cefr)
    }

    @Test
    fun theScoreNeverLeavesTheBandOfTheMasteredLevel() {
        val perfect = LevelEstimator.estimateSkill(ladder(3, 3, 3, 3))!!
        assertEquals(Cefr.C1, perfect.cefr)
        assertTrue(perfect.score < Cefr.C1.endExclusive)
    }

    @Test
    fun failingEverythingGivesTheLowestLevelTested() {
        val e = LevelEstimator.estimateSkill(ladder(0, 0, 0, 0))!!
        assertEquals(Cefr.A2, e.cefr)
        assertEquals(Cefr.A2.start, e.score)
    }

    @Test
    fun missingTheLowestLevelButPassingHigherStillUsesTheHighestMastered() {
        // A guess that happened to be right at the top does not need the levels below to be perfect.
        assertEquals(Cefr.B2, LevelEstimator.estimateSkill(ladder(1, 2, 3, 1))!!.cefr)
    }

    @Test
    fun sixtyPercentIsTheLineForMastery() {
        assertEquals(Cefr.B1, LevelEstimator.estimateSkill(listOf(at(Cefr.A2, 5, 5), at(Cefr.B1, 3, 5), at(Cefr.B2, 2, 5)))!!.cefr)
        assertEquals(Cefr.A2, LevelEstimator.estimateSkill(listOf(at(Cefr.A2, 5, 5), at(Cefr.B1, 2, 5)))!!.cefr)
    }

    @Test
    fun sameAnswersAlwaysGiveTheSameLevel() {
        assertEquals(LevelEstimator.estimateSkill(ladder(3, 2, 1, 0)), LevelEstimator.estimateSkill(ladder(3, 2, 1, 0)))
    }

    @Test
    fun theOverallLevelAveragesTheCoreSkillsOnly() {
        val skills = mapOf(
            "listening" to SkillEstimate(60, Cefr.B2),
            "reading" to SkillEstimate(40, Cefr.B1),
            "grammar" to SkillEstimate(95, Cefr.C2),
        )
        val overall = LevelEstimator.overall(skills)!!
        assertEquals(50, overall.score)
        assertEquals(Cefr.B1, overall.cefr)
    }

    @Test
    fun withNoCoreSkillTheOverallFallsBackToWhatWasAssessed() {
        assertEquals(40, LevelEstimator.overall(mapOf("grammar" to SkillEstimate(40, Cefr.B1)))!!.score)
        // fluency and pronunciation count towards the overall level; grammar and vocabulary are shown but not averaged
        val six = mapOf(
            "grammar" to SkillEstimate(90, Cefr.C1), "vocabulary" to SkillEstimate(90, Cefr.C1), "reading" to SkillEstimate(40, Cefr.B1),
            "listening" to SkillEstimate(40, Cefr.B1), "fluency" to SkillEstimate(30, Cefr.A2), "pronunciation" to SkillEstimate(50, Cefr.B1),
        )
        assertEquals(40, LevelEstimator.overall(six)!!.score)
        assertNull(LevelEstimator.overall(emptyMap()))
    }

    @Test
    fun aLevelMovesAtMostOneStepPerTest() {
        assertEquals(Cefr.C1, LevelEstimator.settle(null, Cefr.C1))
        assertEquals(Cefr.B2, LevelEstimator.settle(Cefr.B1, Cefr.C1))
        assertEquals(Cefr.B1, LevelEstimator.settle(Cefr.B2, Cefr.A2))
        assertEquals(Cefr.B1, LevelEstimator.settle(Cefr.B1, Cefr.B1))
        assertEquals(Cefr.C2, LevelEstimator.settle(Cefr.C2, Cefr.C2))
    }
}
