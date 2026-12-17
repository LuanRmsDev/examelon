package app.examelon.shared.exam.det

import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DuolingoEnglishTestTest {
    private fun at(level: Cefr, through: Double = 0.0) = SkillEstimate(level.start + (level.width * through).toInt(), level)

    private fun all(level: Cefr, through: Double = 0.0) =
        mapOf("reading" to at(level, through), "writing" to at(level, through), "listening" to at(level, through), "fluency" to at(level, through))

    @Test
    fun theProfileIsSoundAndHasTheGuidesSizesAndTimers() {
        val p = DuolingoEnglishTest.profile
        assertEquals(emptyList(), p.problems())
        assertEquals(listOf("reading", "listening", "writing", "speaking"), p.sections.map { it.skill })
        assertEquals(listOf(16, 8, 4, 12), p.sections[0].tasks.map { it.items }, "middle of 15–18, 6–9, 3–6, and two passages of six")
        assertEquals(listOf(7, 18), p.sections[1].tasks.map { it.items }, "Listen and Type, then two scenarios of 3 gaps, 5 turns and a summary")
        assertEquals(listOf(3, 2, 1), p.sections[2].tasks.map { it.items }, "Interactive Writing is the question and its follow-up")
        assertEquals(listOf(1, 1, 7, 1), p.sections[3].tasks.map { it.items })
        assertEquals(listOf(1860, 1350, 1020, 675), p.sections.map { it.seconds })
        assertEquals(3, p.sections[1].audioPlays, "Listen and Type plays up to three times")
        assertTrue(p.sections[0].adaptive && p.sections[1].adaptive)
        assertTrue(p.countsTowardLevel, "the official table covers A1 to C2")
    }

    @Test
    fun eachTaskCarriesTheGuidesOwnTimersAndRules() {
        val tasks = DuolingoEnglishTest.profile.sections.flatMap { it.tasks }.associateBy { it.type }
        assertEquals(5, tasks.getValue("read_and_select").itemSeconds)
        assertEquals(20, tasks.getValue("fill_in_the_blanks").itemSeconds)
        assertEquals(180, tasks.getValue("read_and_complete").itemSeconds)
        assertEquals(60, tasks.getValue("listen_and_type").itemSeconds)
        val listening = tasks.getValue("interactive_listening")
        assertEquals(390 + 75, listening.partSeconds)
        assertTrue(listening.feedback && listening.segments, "turns are marked as they go and play only their own line")
        assertEquals("writing", listening.writtenSkill, "the summary counts toward Writing")
        assertEquals(0, tasks.getValue("write_about_photo").audioPlays, "a photo task plays nothing")
        assertTrue(tasks.getValue("speak_about_photo").photo)
        assertEquals(20, tasks.getValue("read_then_speak").prepSeconds)
        assertEquals(35, tasks.getValue("interactive_speaking").itemSeconds)
        assertEquals("interview", tasks.getValue("interactive_speaking").speakingTask)
    }

    @Test
    fun theCefrLabelFollowsTheOfficialTableAtEveryEdge() {
        assertEquals("C2", DuolingoEnglishTest.cefrLabel(160))
        assertEquals("C2", DuolingoEnglishTest.cefrLabel(155))
        assertEquals("C1", DuolingoEnglishTest.cefrLabel(150))
        assertEquals("C1", DuolingoEnglishTest.cefrLabel(130))
        assertEquals("B2", DuolingoEnglishTest.cefrLabel(125))
        assertEquals("B2", DuolingoEnglishTest.cefrLabel(100))
        assertEquals("B1", DuolingoEnglishTest.cefrLabel(95))
        assertEquals("B1", DuolingoEnglishTest.cefrLabel(60))
        assertEquals("A1–A2", DuolingoEnglishTest.cefrLabel(55))
        assertEquals("A1–A2", DuolingoEnglishTest.cefrLabel(10))
    }

    @Test
    fun aLevelStartsAtItsBandAndRisesThroughItInStepsOfFive() {
        assertEquals(10, DuolingoEnglishTest.scaleScore(at(Cefr.A1)))
        assertEquals(60, DuolingoEnglishTest.scaleScore(at(Cefr.B1)))
        assertEquals(100, DuolingoEnglishTest.scaleScore(at(Cefr.B2)))
        assertEquals(130, DuolingoEnglishTest.scaleScore(at(Cefr.C1)))
        assertEquals(155, DuolingoEnglishTest.scaleScore(at(Cefr.C2)))
        assertEquals(160, DuolingoEnglishTest.scaleScore(SkillEstimate(100, Cefr.C2)))
        for (level in Cefr.entries) {
            val low = DuolingoEnglishTest.scaleScore(at(level, 0.0))
            val high = DuolingoEnglishTest.scaleScore(at(level, 0.99))
            assertTrue(low <= high, "$level: $low $high")
            assertEquals(0, low % 5); assertEquals(0, high % 5)
            val expected = if (level == Cefr.A1 || level == Cefr.A2) "A1–A2" else level.name
            assertEquals(expected, DuolingoEnglishTest.cefrLabel(low), "$level low")
            assertEquals(expected, DuolingoEnglishTest.cefrLabel(high), "$level high")
        }
    }

    @Test
    fun a1AndA2ShareTheBottomBandA1BelowA2() {
        val a1 = DuolingoEnglishTest.scaleScore(at(Cefr.A1, 0.5))
        val a2 = DuolingoEnglishTest.scaleScore(at(Cefr.A2, 0.5))
        assertTrue(a1 < a2 && a2 <= 55, "$a1 $a2")
        assertEquals("A1–A2", DuolingoEnglishTest.cefrLabel(a2))
    }

    @Test
    fun theOverallIsTheAverageRoundedUpToTheNextFive() {
        // The guide's own example: 90, 100, 110 and 120 give 105.
        assertEquals(105, DuolingoEnglishTest.averageRoundedUp(listOf(90, 100, 110, 120)))
        // 100, 100, 100, 105 average 101.25: up to 105, never down to 100.
        assertEquals(105, DuolingoEnglishTest.averageRoundedUp(listOf(100, 100, 100, 105)))
        assertEquals(115, DuolingoEnglishTest.averageRoundedUp(listOf(110, 120)), "the guide's literacy example")
        assertEquals(160, DuolingoEnglishTest.averageRoundedUp(listOf(160, 160)))
        assertEquals(10, DuolingoEnglishTest.averageRoundedUp(listOf(10, 10)))
    }

    @Test
    fun aResultHasFourSubscoresFourCombinedAndAnOverallWithRanges() {
        val r = assertNotNull(DuolingoEnglishTest.result(all(Cefr.B2, 0.5)))
        assertEquals(DuolingoEnglishTest.SUBSCORES.toSet(), r.subscores.keys)
        assertEquals(setOf("comprehension", "conversation", "literacy", "production"), r.combined.keys)
        assertEquals("B2", r.overall.cefrLabel)
        assertEquals(r.overall.best - DuolingoEnglishTest.RANGE, r.overall.low)
        assertEquals(r.overall.best + DuolingoEnglishTest.RANGE, r.overall.high)
    }

    @Test
    fun rangesStayOnTheScale() {
        val top = assertNotNull(DuolingoEnglishTest.result(all(Cefr.C2, 0.99)))
        assertEquals(160, top.overall.high)
        val bottom = assertNotNull(DuolingoEnglishTest.result(all(Cefr.A1)))
        assertEquals(10, bottom.overall.low)
        assertEquals("A1–A2", bottom.overall.cefrLabel)
    }

    @Test
    fun aSkillThatWasNotMeasuredGivesNoResult() {
        assertNull(DuolingoEnglishTest.result(all(Cefr.B1) - "writing"))
        assertNull(DuolingoEnglishTest.result(all(Cefr.B1) - "fluency"))
    }
}
