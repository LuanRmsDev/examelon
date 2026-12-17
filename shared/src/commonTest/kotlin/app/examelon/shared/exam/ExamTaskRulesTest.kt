package app.examelon.shared.exam

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExamTaskRulesTest {
    private fun profile(vararg sections: ExamSection) = ExamProfile("x", "X", "2026-12", sections.toList())
    private val levels = listOf("B1")

    @Test
    fun aTaskWithSoundRulesHasNoProblems() {
        val p = profile(
            ExamSection("listening", "Listening", 600, listOf(ExamTask("t", "T", 4, levels, itemSeconds = 60, audioPlays = ExamTask.UNLIMITED_PLAYS, writtenSkill = "writing"))),
            ExamSection("speaking", "Speaking", 300, listOf(ExamTask("p", "P", 1, levels, itemSeconds = 90, prepSeconds = 20, photo = true), ExamTask("i", "I", 2, levels, speakingTask = "interview"))),
        )
        assertEquals(emptyList(), p.problems())
    }

    @Test
    fun negativeTimesAnUnknownSkillAndAMisplacedPhotoAreProblems() {
        val p = profile(
            ExamSection("reading", "Reading", 600, listOf(
                ExamTask("a", "A", 1, levels, itemSeconds = -1),
                ExamTask("b", "B", 1, levels, audioPlays = -2),
                ExamTask("c", "C", 1, levels, writtenSkill = "grammar"),
                ExamTask("d", "D", 1, levels, photo = true),
            )),
        )
        val problems = p.problems()
        assertTrue(problems.any { "times cannot be negative" in it }, problems.toString())
        assertTrue(problems.any { "audio plays cannot be negative" in it }, problems.toString())
        assertTrue(problems.any { "unknown skill grammar" in it }, problems.toString())
        assertTrue(problems.any { "only speaking tasks take a photo" in it }, problems.toString())
    }

    @Test
    fun aNewSpeakingTaskMustSayWhereItsPromptsComeFrom() {
        val p = profile(ExamSection("speaking", "Speaking", 300, listOf(ExamTask("talk", "Talk", 1, levels))))
        assertTrue(p.problems().any { "needs its prompts" in it })
        // The two task types written before the rule keep working.
        val old = profile(ExamSection("speaking", "Speaking", 300, listOf(ExamTask("listen_repeat", "Repeat", 1, levels), ExamTask("speak_interview", "Interview", 1, levels))))
        assertEquals(emptyList(), old.problems())
    }
}
