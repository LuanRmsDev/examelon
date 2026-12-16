package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.data.jdbc.JdbcMockRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.data.jdbc.JdbcSpeakingRepository
import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.listening.ListeningBundle
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.domain.mock.ielts.IeltsMock
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.server.domain.speaking.StoredPrompt
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.SpeakingTask
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Semaphore
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The IELTS Academic mock test built from the real content files in git (`exams/ielts-academic/`), not from fakes. */
class IeltsMockTest {
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = Instant.parse("2026-12-14T10:00:00Z")
    }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val listeningRepo = JdbcListeningRepository(db)
    private var ids = 0

    private fun load(withListening: Boolean = true) {
        for (file in File("../exams/ielts-academic/content/exercises").listFiles { f -> f.extension == "json" }.orEmpty()) for (f in ExerciseBundle.parse(file.readText()).sets) {
            exerciseRepo.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title, f.topic, f.level, f.exams, f.instructions, f.passage, f.timeLimitSec, f.items, "published"))
        }
        if (!withListening) return
        val bundle = ListeningBundle.parse(File("../exams/ielts-academic/content/listening/listening.json").readText())
        bundle.storedPassages(imageKey = { null }) { "audio/${it.id}.m4a" }.forEach(listeningRepo::savePassage)
        bundle.storedQuestions().forEach(listeningRepo::saveQuestion)
    }

    private fun service(partial: Boolean, speaking: SpeakingService? = null) = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(IeltsMock), JdbcMockRepository(db),
        ResultsService(JdbcResultsRepository(db), { clock.instant() }), PlanService(JdbcPlanRepository(db), clock), null, clock, Random(5), { "ielts-${ids++}" },
        allowPartial = partial, listening = listeningRepo, cdnBaseUrl = "https://cdn.test", speaking = speaking,
    )

    private fun byTask(start: MockSectionStart) = start.parts.groupBy { it.task }.mapValues { (_, parts) -> parts.sumOf { it.set.items.size } }

    @Test
    fun withoutRecordingsTheExamIsNotOfferedAndSaysWhatIsMissing() {
        kotlinx.coroutines.runBlocking {
            load(withListening = false)
            val exam = service(partial = false).exams().exams.single()
            assertTrue(!exam.available)
            assertTrue("Part 1: Everyday conversation" in exam.note.orEmpty(), exam.note.orEmpty())
            assertTrue("Passage 1" !in exam.note.orEmpty() && "Task 2: Essay" !in exam.note.orEmpty(), "reading and writing are there: ${exam.note}")
        }
    }

    @Test
    fun theTestHasTheRealSectionsAndSizesAndOnlyContentWrittenForIt() {
        kotlinx.coroutines.runBlocking {
            load()
            val s = service(partial = true)
            val session = s.start("u1", "ielts_academic")
            assertEquals(listOf(30 * 60, 60 * 60, 60 * 60, 14 * 60), session.sections.map { it.seconds })

            val listening = s.startSection("u1", session.id, 0)
            assertEquals(
                mapOf("Part 1: Everyday conversation" to 10, "Part 2: Everyday talk" to 10, "Part 3: Academic discussion" to 10, "Part 4: Academic lecture" to 10),
                byTask(listening),
            )
            assertTrue(listening.parts.flatMap { it.set.items }.all { it.audioUrl?.startsWith("https://cdn.test/audio/") == true })
            assertTrue(listening.parts.all { it.set.passage == null }, "a recording's transcript is never sent")
            s.submit("u1", session.id, 0, MockSubmit(emptyList()))

            val reading = s.startSection("u1", session.id, 1)
            assertEquals(mapOf("Passage 1" to 13, "Passage 2" to 13, "Passage 3" to 14), byTask(reading))
            assertTrue(reading.parts.all { !it.set.passage.isNullOrBlank() }, "every passage is shown with its questions")
            s.submit("u1", session.id, 1, MockSubmit(emptyList()))

            val writing = s.startSection("u1", session.id, 2)
            assertEquals(mapOf("Task 1: Describe data" to 1, "Task 2: Essay" to 1), byTask(writing))
        }
    }

    @Test
    fun everyInterviewQuestionIsShownEvenWhenThereAreMorePromptsThanOnePage() {
        kotlinx.coroutines.runBlocking {
            load()
            val prompts = JdbcSpeakingRepository(db)
            // More than one page of prompts (a page is 50): the questions chosen must all come back with their text.
            repeat(150) { n ->
                prompts.savePrompt(StoredPrompt("iv-$n", SpeakingTask.INTERVIEW, "Question $n", "Interview question number $n?", listOf("A1", "A2", "B1", "B2", "C1")[n % 5], listOf("ielts_academic"), 0, 30, "published"))
            }
            val s = service(partial = true, speaking = SpeakingService(prompts, null, Semaphore(1)))
            val session = s.start("u1", "ielts_academic")
            for (i in 0..2) { s.startSection("u1", session.id, i); s.submit("u1", session.id, i, MockSubmit(emptyList())) }
            val speaking = s.startSection("u1", session.id, 3)
            assertEquals(8, speaking.speaking.size)
            assertTrue(speaking.speaking.all { !it.prompt.isNullOrBlank() }, "a question came without its text: ${speaking.speaking.map { it.prompt }}")
            assertEquals(8, speaking.speaking.mapNotNull { it.prompt }.toSet().size, "the same question was used twice")
        }
    }

    @Test
    fun everyPartHasASmallPoolSoASecondTestIsNotTheSame() {
        kotlinx.coroutines.runBlocking {
            load()
            val sets = exerciseRepo.allRows().filter { it.topic.startsWith("ielts_passage_") }.groupBy { it.topic }
            assertEquals(setOf("ielts_passage_1", "ielts_passage_2", "ielts_passage_3"), sets.keys)
            assertTrue(sets.values.all { it.size >= 3 }, "each passage slot needs at least 3 passages: ${sets.mapValues { it.value.size }}")
            val recordings = ListeningBundle.parse(File("../exams/ielts-academic/content/listening/listening.json").readText()).passages.groupBy { it.taskType }
            assertEquals(4, recordings.size)
            assertTrue(recordings.values.all { it.size >= 3 }, "each listening part needs at least 3 recordings: ${recordings.mapValues { it.value.size }}")

            val s = service(partial = true)
            suspend fun readingOf(id: String): List<String> {
                s.startSection("u1", id, 0)
                s.submit("u1", id, 0, MockSubmit(emptyList()))
                return s.startSection("u1", id, 1).parts.map { it.set.summary.id }
            }
            val first = readingOf(s.start("u1", "ielts_academic").id)
            val second = readingOf(s.start("u1", "ielts_academic").id)
            val third = readingOf(s.start("u1", "ielts_academic").id)
            assertTrue(setOf(first, second, third).size > 1, "three tests drew the same passages: $first")
        }
    }

    @Test
    fun aFinishedTestGivesBandsOnTheIeltsScale() {
        kotlinx.coroutines.runBlocking {
            load()
            val s = service(partial = true)
            val session = s.start("u1", "ielts_academic")
            val taken = session.sections.indices.filter { it < 2 }
            for (i in taken) {
                val start = s.startSection("u1", session.id, i)
                val answers = start.parts.flatMapIndexed { p, part -> part.set.items.map { PlacementAnswer(p, it.id, listOf("a")) } }
                s.submit("u1", session.id, i, MockSubmit(answers))
            }
            val result = s.finish("u1", session.id)
            assertEquals("ielts_academic", result.exam)
            assertTrue(result.scale.contains("band 0 to 9"), result.scale)
            val bands = (result.sections + listOfNotNull(result.overall)).map { it.best.toDouble() }
            assertTrue(bands.all { it in 0.0..9.0 && (it * 2) % 1.0 == 0.0 }, "bands come in halves: $bands")
            assertTrue(result.notes.any { "not an official IELTS band" in it })
        }
    }
}
