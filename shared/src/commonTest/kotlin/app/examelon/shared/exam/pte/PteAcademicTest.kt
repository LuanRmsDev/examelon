package app.examelon.shared.exam.pte

import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PteAcademicTest {
    private fun at(level: Cefr, through: Double = 0.0) = SkillEstimate(level.start + (level.width * through).toInt(), level)

    private fun all(level: Cefr, through: Double = 0.0) =
        mapOf("reading" to at(level, through), "writing" to at(level, through), "listening" to at(level, through), "fluency" to at(level, through))

    @Test
    fun theProfileIsSoundAndHasTheGuidesSizes() {
        val p = PteAcademic.profile
        assertEquals(emptyList(), p.problems())
        assertEquals(listOf("speaking", "writing", "reading", "listening"), p.sections.map { it.skill }, "Part 1 split in two keeps the real order")
        assertEquals(listOf(6, 10, 5, 2, 5, 2, 2), p.sections[0].tasks.map { it.items }, "middle of 6–7, 10–12, 5–6, 2–3, 5–6, 2–3, 2–3")
        assertEquals(listOf(2, 1), p.sections[1].tasks.map { it.items })
        assertEquals(listOf(20, 2, 2, 4, 2), p.sections[2].tasks.map { it.items }, "five texts of four gaps, then 2–3, 2–3, 4–5, 2–3")
        assertEquals(listOf(1, 2, 2, 2, 2, 1, 2, 3), p.sections[3].tasks.map { it.items })
        assertEquals(27 * 60, p.sections[2].seconds, "inside the part's 23–30 minutes")
        assertEquals(35 * 60, p.sections[3].seconds, "inside the part's 31–39 minutes")
        val partOne = (p.sections[0].seconds + p.sections[1].seconds) / 60
        assertTrue(partOne in 70..84, "Part 1 is 76–84 minutes in the real test: $partOne")
        assertEquals(1, p.sections[3].audioPlays, "every listening recording plays once")
        assertTrue(p.countsTowardLevel, "the scale covers A2 to C2, and below A2")
    }

    @Test
    fun integratedQuestionsCountInTheirSecondSkill() {
        val tasks = PteAcademic.profile.sections.flatMap { it.tasks }.associateBy { it.type }
        assertEquals("listening", tasks.getValue("retell_lecture").alsoCounts)
        assertEquals("listening", tasks.getValue("answer_short_question").alsoCounts)
        assertEquals("listening", tasks.getValue("summarize_group_discussion").alsoCounts)
        assertEquals("reading", tasks.getValue("summarize_written_text").alsoCounts)
        assertEquals("writing", tasks.getValue("summarize_spoken_text").alsoCounts)
        assertEquals("writing", tasks.getValue("write_from_dictation").alsoCounts)
        assertEquals("reading", tasks.getValue("highlight_incorrect_words").alsoCounts)
        assertEquals("reading", tasks.getValue("read_aloud").alsoCounts)
        assertEquals("listening", tasks.getValue("listen_repeat").alsoCounts)
        assertNull(tasks.getValue("describe_image").alsoCounts)
    }

    @Test
    fun speakingQuestionsCarryPearsonsTimers() {
        val tasks = PteAcademic.profile.sections[0].tasks.associateBy { it.type }
        assertEquals(15, tasks.getValue("listen_repeat").itemSeconds)
        assertEquals(25, tasks.getValue("describe_image").prepSeconds)
        assertEquals(40, tasks.getValue("describe_image").itemSeconds)
        assertTrue(tasks.getValue("describe_image").photo)
        assertEquals(120, tasks.getValue("summarize_group_discussion").itemSeconds)
        assertEquals(0, tasks.getValue("answer_short_question").prepSeconds, "the microphone opens when the question ends")
        assertTrue(listOf("retell_lecture", "answer_short_question", "summarize_group_discussion").all { tasks.getValue(it).listenFirst })
        assertEquals("short_answer", tasks.getValue("answer_short_question").speakingTask, "marked against the accepted answers")
        assertEquals("retell", tasks.getValue("retell_lecture").speakingTask, "marked against the key points")
    }

    @Test
    fun aProfileRefusesAWrongSecondSkillOrARecordingOutsideSpeaking() {
        fun problems(skill: String, task: ExamTask) = ExamProfile("x", "X", "2026-12", listOf(ExamSection(skill, "S", 60, listOf(task)))).problems()
        assertTrue(problems("reading", ExamTask("t", "T", 1, listOf("B1"), alsoCounts = "reading")).isNotEmpty(), "the section's own skill")
        assertTrue(problems("reading", ExamTask("t", "T", 1, listOf("B1"), alsoCounts = "maths")).isNotEmpty())
        assertTrue(problems("reading", ExamTask("t", "T", 1, listOf("B1"), listenFirst = true)).isNotEmpty())
        assertTrue(problems("speaking", ExamTask("t", "T", 1, listOf("B1"), listenFirst = true, photo = true)).isNotEmpty())
        assertEquals(emptyList(), problems("speaking", ExamTask("t", "T", 1, listOf("B1"), listenFirst = true, alsoCounts = "listening")))
    }

    @Test
    fun theCefrLabelFollowsPearsonsAlignmentAtEveryEdge() {
        assertEquals("C2", PteAcademic.cefrLabel(90))
        assertEquals("C2", PteAcademic.cefrLabel(85))
        assertEquals("C1", PteAcademic.cefrLabel(84))
        assertEquals("C1", PteAcademic.cefrLabel(76))
        assertEquals("B2", PteAcademic.cefrLabel(75))
        assertEquals("B2", PteAcademic.cefrLabel(59))
        assertEquals("B1", PteAcademic.cefrLabel(58))
        assertEquals("B1", PteAcademic.cefrLabel(43))
        assertEquals("A2", PteAcademic.cefrLabel(42))
        assertEquals("A2", PteAcademic.cefrLabel(30))
        assertEquals("below A2", PteAcademic.cefrLabel(29))
        assertEquals("below A2", PteAcademic.cefrLabel(10))
    }

    @Test
    fun aLevelStartsAtItsBandAndRisesThroughIt() {
        assertEquals(10, PteAcademic.scaleScore(at(Cefr.A1)))
        assertEquals(30, PteAcademic.scaleScore(at(Cefr.A2)))
        assertEquals(43, PteAcademic.scaleScore(at(Cefr.B1)))
        assertEquals(59, PteAcademic.scaleScore(at(Cefr.B2)))
        assertEquals(76, PteAcademic.scaleScore(at(Cefr.C1)))
        assertEquals(85, PteAcademic.scaleScore(at(Cefr.C2)))
        assertEquals(90, PteAcademic.scaleScore(SkillEstimate(100, Cefr.C2)))
        for (level in Cefr.entries) {
            val low = PteAcademic.scaleScore(at(level, 0.0))
            val high = PteAcademic.scaleScore(at(level, 0.99))
            assertTrue(low < high, "$level rises through its band: $low $high")
            val expected = if (level == Cefr.A1) "below A2" else level.name
            assertEquals(expected, PteAcademic.cefrLabel(low), "$level low")
            assertEquals(expected, PteAcademic.cefrLabel(high), "$level high")
        }
    }

    @Test
    fun aResultHasFourSkillsAndAnOverallWithRanges() {
        val r = assertNotNull(PteAcademic.result(all(Cefr.B2, 0.5)))
        assertEquals(PteAcademic.SKILL_ORDER.toSet(), r.skills.keys)
        assertEquals("B2", r.overall.cefrLabel)
        assertEquals(r.overall.best - PteAcademic.RANGE, r.overall.low)
        assertEquals(r.overall.best + PteAcademic.RANGE, r.overall.high)
    }

    @Test
    fun theOverallIsTheRoundedAverageOfTheFour() {
        val skills = mapOf("listening" to at(Cefr.B1), "reading" to at(Cefr.B2), "writing" to at(Cefr.C1), "fluency" to at(Cefr.C2))
        val r = assertNotNull(PteAcademic.result(skills))
        assertEquals(66, r.overall.best, "(43 + 59 + 76 + 85) / 4 = 65.75")
    }

    @Test
    fun rangesStayOnTheScale() {
        val top = assertNotNull(PteAcademic.result(all(Cefr.C2, 0.99)))
        assertEquals(90, top.overall.high)
        val bottom = assertNotNull(PteAcademic.result(all(Cefr.A1)))
        assertEquals(10, bottom.overall.low)
        assertEquals("below A2", bottom.overall.cefrLabel)
    }

    @Test
    fun aSkillThatWasNotMeasuredGivesNoResult() {
        assertNull(PteAcademic.result(all(Cefr.B1) - "writing"))
        assertNull(PteAcademic.result(all(Cefr.B1) - "fluency"))
    }
}
