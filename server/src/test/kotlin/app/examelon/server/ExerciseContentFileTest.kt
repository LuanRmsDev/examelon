
package app.examelon.server

import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.shared.exercise.TaskTypes
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The sets kept in git must pass the same gate the dashboard applies on import, and fit its limits. */
class ExerciseContentFileTest {
    // Shared sets in content/exercises, and the sets only one exam uses in exams/<exam>/content/exercises.
    private val files = (listOf(File("../content/exercises")) + File("../exams").listFiles { f -> f.isDirectory }.orEmpty().map { File(it, "content/exercises") })
        .flatMap { dir -> dir.listFiles { f -> f.extension == "json" }.orEmpty().toList() }.sortedBy { it.name }
    private val sets get() = files.flatMap { ExerciseBundle.parse(it.readText()).sets }

    @Test
    fun everyFilePassesTheQualityGateAndFitsAnImport() {
        assertTrue(files.isNotEmpty(), "no JSON files in content/exercises (tests run from server/)")
        for (file in files) {
            assertTrue(file.length() <= 400_000, "${file.name} is ${file.length()} bytes: the dashboard accepts at most 400,000")
            assertEquals(emptyList(), ExerciseBundle.parse(file.readText()).problems(), file.name)
        }
    }

    @Test
    fun everyTopicHasANameAndADescriptionForPractice() {
        // Practice lists topics as task types: one without an entry in TaskTypes would show its code and no description.
        val missing = sets.map { it.skill to it.topic }.distinct().filter { (area, topic) -> TaskTypes.of(area, topic).description.isBlank() }
        assertEquals(emptyList(), missing, "add these to shared/.../exercise/TaskTypes.kt")
        val listening = (sequenceOf(File("../content/listening")) + File("../exams").listFiles().orEmpty().map { File(it, "content") }.asSequence())
            .flatMap { it.walk() }.filter { it.name == "listening.json" }
            .flatMap { Regex("\"taskType\"\\s*:\\s*\"([a-z_]+)\"").findAll(it.readText()).map { m -> m.groupValues[1] } }.toSet()
        assertEquals(emptySet(), listening.filter { TaskTypes.of(TaskTypes.LISTENING, it).description.isBlank() }.toSet(), "listening task types without an entry")
    }

    @Test
    fun idsAndPromptsAreUnique() {
        assertEquals(emptyList(), sets.groupBy { it.id }.filter { it.value.size > 1 }.keys.toList(), "duplicate set ids")
        val prompts = sets.flatMap { s -> s.items.map { s.id to (it.engine.name + it.audioClipId.orEmpty() + it.prompt + it.options.joinToString { o -> o.text }).lowercase().filter { c -> c.isLetterOrDigit() } } }
        assertEquals(emptyList(), prompts.groupBy { it.second }.filter { it.value.size > 1 }.values.map { v -> v.map { it.first } }, "the same question twice")
    }

    @Test
    fun thereAreMoreThanAThousandItemsAcrossAllLevelsAndEveryEngine() {
        val items = sets.flatMap { it.items }
        assertTrue(items.size >= 1_000, "only ${items.size} items")
        // General vocabulary practice that no exam asks for in this form (real or fake words) is the one kind with no exam.
        assertTrue(sets.all { it.exams.isNotEmpty() || it.topic in GENERAL_TOPICS }, "every set must say which exams it prepares for")
        assertTrue(sets.map { it.level }.toSet().containsAll(listOf("A2", "B1", "B2", "C1")), "A2 to C1 must all have sets")
        assertEquals(setOf("grammar", "vocabulary", "reading", "writing", "listen_write", "read_write"), sets.map { it.skill }.toSet())
        assertTrue(sets.map { it.topic }.toSet().size >= 20, "too few topics")
        assertEquals(setOf("MULTIPLE_CHOICE", "FILL_BLANKS", "ORDERING", "TRUE_FALSE_NG", "MATCHING", "WRITTEN_RESPONSE", "DICTATION", "HIGHLIGHT"), items.map { it.engine.name }.toSet())
        // Each gap of a text to complete (complete the text: one paragraph, ten gaps) counts as a question. An exam's own set may
        // be one task of that exam's format, as the exam gives it: one passage and its question (PTE Reorder Paragraphs).
        val ownTopics = File("../exams").listFiles { f -> f.isDirectory }.orEmpty().map { it.name.substringBefore('-') + "_" }
        val small = sets.filter { it.skill != "writing" && it.skill != "read_write" && ownTopics.none { p -> it.topic.startsWith(p) } }
            .filter { s -> s.items.sumOf { maxOf(1, if (it.engine.name == "FILL_BLANKS") it.key.slots.size else 1) } < 4 }
        assertEquals(emptyList(), small.map { it.id }, "a set needs at least four questions")
    }

    @Test
    fun readingHasAThousandQuestionsEachOnAPassage() {
        val reading = sets.filter { it.skill == "reading" }
        assertTrue(reading.flatMap { it.items }.size >= 1_000, "only ${reading.flatMap { it.items }.size} reading questions")
        val engines = reading.flatMap { it.items }.map { it.engine.name }.toSet()
        assertTrue(engines.containsAll(listOf("TRUE_FALSE_NG", "MATCHING", "ORDERING", "FILL_BLANKS", "MULTIPLE_CHOICE")), "missing engines: $engines")
        assertTrue(reading.any { "ielts_academic" in it.exams } && reading.any { "toeic_lr" in it.exams } && reading.any { "cambridge_c1_advanced" in it.exams })
    }

    @Test
    fun writingHasAThousandTasksOfEveryKindForManyExams() {
        val writing = sets.filter { it.skill == "writing" }
        assertTrue(writing.size >= 1_000, "only ${writing.size} writing tasks")
        // One task per set; an answer with a follow-up is a question and its follow-up.
        assertTrue(writing.all { it.items.all { i -> i.engine.name == "WRITTEN_RESPONSE" } && (it.items.size == 1 || (it.topic == "answer_and_follow_up" && it.items.size == 2)) })
        assertTrue(writing.map { it.topic }.toSet().size >= 14, "too few task types")
        val exams = writing.flatMap { it.exams }.toSet()
        assertTrue(exams.containsAll(listOf("ielts_academic", "ielts_general", "toefl_ibt", "cambridge_b2_first", "cambridge_c1_advanced", "cambridge_c2_proficiency", "pte_academic", "toeic_lr", "svar")), "exams: $exams")
    }

    @Test
    fun listeningAndWritingAndReadingAndWritingHaveAThousandItemsEachForManyExams() {
        val lw = sets.filter { it.skill == "listen_write" }
        val rw = sets.filter { it.skill == "read_write" }
        assertTrue(lw.sumOf { it.items.size } >= 1_000 && rw.sumOf { it.items.size } >= 1_000, "listen_write ${lw.sumOf { it.items.size }}, read_write ${rw.sumOf { it.items.size }}")
        assertTrue(lw.all { s -> s.items.all { it.audioClipId != null } })
        assertEquals(setOf("DICTATION", "FILL_BLANKS", "ORDERING", "MULTIPLE_CHOICE"), lw.flatMap { it.items }.map { it.engine.name }.toSet())
        assertTrue(lw.map { it.topic }.toSet().size >= 5 && rw.map { it.topic }.toSet().size >= 10, "task types")
        for (group in listOf(lw, rw)) {
            val exams = group.flatMap { it.exams }.toSet()
            assertTrue(exams.containsAll(listOf("ielts_academic", "ielts_general", "toefl_ibt", "cambridge_b2_first", "cambridge_c1_advanced", "pte_academic", "toeic_lr", "svar")), "exams: $exams")
        }
        assertTrue(rw.all { !it.passage.isNullOrBlank() })
        // The clips themselves live in the production catalog: the import checks that each exists.
        assertTrue(lw.flatMap { it.items }.all { Regex("lr-\\d{3,5}").matches(it.audioClipId.orEmpty()) }, "audio clip ids look like lr-123")
    }

    private companion object {
        val GENERAL_TOPICS = setOf("real_or_fake_words")
    }
}
