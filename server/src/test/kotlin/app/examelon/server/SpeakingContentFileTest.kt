
package app.examelon.server

import app.examelon.server.domain.speaking.SpeakingBundle
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The prompts kept in git must pass the same gate the dashboard applies on import, and fit its limits. */
class SpeakingContentFileTest {
    private val files = File("../content/speaking").listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }

    /** Prompts only one exam uses, in `exams/<exam>/content/speaking/`: the same gate, and ids unique with the shared ones. */
    private val examFiles = File("../exams").listFiles { f -> f.isDirectory }.orEmpty()
        .flatMap { File(it, "content/speaking").listFiles { f -> f.extension == "json" }.orEmpty().toList() }.sortedBy { it.path }

    @Test
    fun everyExamsOwnPromptPassesTheGateAndIsTaggedForThatExamOnly() {
        for (file in examFiles) {
            val bundle = SpeakingBundle.parse(file.readText())
            assertEquals(emptyList(), bundle.problems(), file.path)
            val exam = file.parentFile.parentFile.parentFile.name.replace('-', '_')
            assertTrue(bundle.prompts.all { it.exams == listOf(exam) }, "${file.path}: an exam's own prompts are tagged for it alone ($exam)")
        }
        val ids = (files + examFiles).flatMap { SpeakingBundle.parse(it.readText()).prompts }.groupBy { it.id }.filter { it.value.size > 1 }.keys
        assertEquals(emptySet(), ids, "duplicate ids")
    }

    @Test
    fun everyFilePassesTheQualityGateAndFitsAnImport() {
        assertTrue(files.isNotEmpty(), "no JSON files in content/speaking (tests run from server/)")
        for (file in files) {
            val bytes = file.length()
            assertTrue(bytes <= 400_000, "${file.name} is $bytes bytes: the dashboard and the server accept at most 400,000 and 500,000")
            val bundle = SpeakingBundle.parse(file.readText())
            assertEquals(emptyList(), bundle.problems(), file.name)
        }
    }

    @Test
    fun idsAndTextsAreUniqueAcrossAllFiles() {
        val prompts = files.flatMap { SpeakingBundle.parse(it.readText()).prompts }
        assertEquals(emptyList(), prompts.groupBy { it.id }.filter { it.value.size > 1 }.keys.toList(), "duplicate ids")
        val texts = prompts.groupBy { it.text.lowercase().filter { c -> c.isLetterOrDigit() } }.filter { it.value.size > 1 }.values.map { it.map { p -> p.id } }
        assertEquals(emptyList(), texts, "the same text under two ids")
    }

    @Test
    fun thereAreAtLeastAThousandPromptsAndEveryTaskTypeHasContent() {
        val prompts = files.flatMap { SpeakingBundle.parse(it.readText()).prompts }
        assertTrue(prompts.size >= 1_900, "only ${prompts.size} prompts")
        val minimum = mapOf(
            "read_aloud" to 400, "speak_topic" to 400, "interview" to 100, "cue_card" to 50, "situation" to 50,
            "short_answer" to 200, "opposite" to 200, "sentence_build" to 100, "retell" to 30,
        )
        for ((task, least) in minimum) assertTrue(prompts.count { it.task == task } >= least, "few prompts for $task")
        assertEquals(app.examelon.shared.api.SpeakingTask.entries.map { it.wire }.toSet(), minimum.keys, "a task type has no minimum here")
        for (level in listOf("B1", "B2", "C1")) assertTrue(prompts.count { it.level == level } >= 300, "few prompts at $level")
    }

    @Test
    fun everyPromptNamesTheExamsItHelpsWith() {
        val prompts = files.flatMap { SpeakingBundle.parse(it.readText()).prompts }
        assertEquals(emptyList(), prompts.filter { it.exams.isEmpty() }.map { it.id }, "prompts without exam tags")
    }
}
