package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.data.jdbc.JdbcMockRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.listening.ListeningBundle
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.domain.mock.cambridge.CambridgeC1Mock
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Cambridge C1 Advanced mock test built from the real content files in git (`exams/cambridge-c1/`), not from fakes. */
class CambridgeC1MockTest {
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
        for (file in File("../exams/cambridge-c1/content/exercises").listFiles { f -> f.extension == "json" }.orEmpty()) for (f in ExerciseBundle.parse(file.readText()).sets) {
            exerciseRepo.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title, f.topic, f.level, f.exams, f.instructions, f.passage, f.timeLimitSec, f.items, "published"))
        }
        if (!withListening) return
        val bundle = ListeningBundle.parse(File("../exams/cambridge-c1/content/listening/listening.json").readText())
        bundle.storedPassages(imageKey = { null }) { "audio/${it.id}.m4a" }.forEach(listeningRepo::savePassage)
        bundle.storedQuestions().forEach(listeningRepo::saveQuestion)
    }

    private fun service(partial: Boolean, speaking: SpeakingService? = null) = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(CambridgeC1Mock), JdbcMockRepository(db),
        ResultsService(JdbcResultsRepository(db), { clock.instant() }), PlanService(JdbcPlanRepository(db), clock), null, clock, Random(5), { "cam-${ids++}" },
        allowPartial = partial, listening = listeningRepo, cdnBaseUrl = "https://cdn.test", speaking = speaking,
    )

    private fun byTask(start: MockSectionStart) = start.parts.groupBy { it.task }.mapValues { (_, parts) -> parts.sumOf { it.set.items.size } }

    @Test
    fun withoutRecordingsTheExamIsNotOfferedAndSaysWhatIsMissing() {
        kotlinx.coroutines.runBlocking {
            load(withListening = false)
            val exam = service(partial = false).exams().exams.single()
            assertTrue(!exam.available)
            assertTrue("Part 1: Three short extracts" in exam.note.orEmpty(), exam.note.orEmpty())
            assertTrue("Part 7: Gapped text" !in exam.note.orEmpty() && "Part 1: Essay" !in exam.note.orEmpty(), "reading and writing are there: ${exam.note}")
        }
    }

    @Test
    fun theTestHasTheRealSectionsAndSizesAndOnlyContentWrittenForIt() {
        kotlinx.coroutines.runBlocking {
            load()
            val s = service(partial = true)
            val session = s.start("u1", "cambridge_c1_advanced")
            assertEquals(listOf(90 * 60, 90 * 60, 40 * 60, 15 * 60), session.sections.map { it.seconds })
            assertEquals(listOf(null, null, 2, 1), session.sections.map { it.audioPlays }, "each recording plays twice in Listening")

            val reading = s.startSection("u1", session.id, 0)
            assertEquals(
                mapOf(
                    "Part 1: Multiple-choice cloze" to 8, "Part 2: Open cloze" to 8, "Part 3: Word formation" to 8, "Part 4: Key word transformation" to 6,
                    "Part 5: Multiple-choice text" to 6, "Part 6: Cross-text multiple matching" to 4, "Part 7: Gapped text" to 6, "Part 8: Multiple matching" to 10,
                ),
                byTask(reading),
            )
            assertEquals(56, reading.parts.sumOf { it.set.items.size })
            s.submit("u1", session.id, 0, MockSubmit(emptyList()))

            val writing = s.startSection("u1", session.id, 1)
            assertEquals(mapOf("Part 1: Essay" to 1, "Part 2: Article, email or letter, report or review" to 1), byTask(writing))
            s.submit("u1", session.id, 1, MockSubmit(emptyList()))

            val listening = s.startSection("u1", session.id, 2)
            assertEquals(
                mapOf(
                    "Part 1: Three short extracts" to 6, "Part 2: Monologue, sentence completion" to 8,
                    "Part 3: Interview, multiple choice" to 6, "Part 4: Five monologues, multiple matching" to 10,
                ),
                byTask(listening),
            )
            assertTrue(listening.parts.flatMap { it.set.items }.all { it.audioUrl?.startsWith("https://cdn.test/audio/") == true })
            assertTrue(listening.parts.all { it.set.passage == null }, "a recording's transcript is never sent")
        }
    }

    @Test
    fun theEasiestStepsOfTheLadderAreThereSoAWeakLearnerCanBePlacedBelowB2() {
        kotlinx.coroutines.runBlocking {
            load()
            val levels = exerciseRepo.allRows().groupBy { it.topic }.mapValues { (_, rows) -> rows.map { it.level }.toSet() }
            assertEquals(setOf("B1"), levels["cambridge_multiple_choice_cloze"])
            val recordings = ListeningBundle.parse(File("../exams/cambridge-c1/content/listening/listening.json").readText()).passages.groupBy { it.taskType }
            assertEquals(setOf("B1"), recordings.getValue("cambridge_extracts").map { it.cefrLevel }.toSet())
        }
    }

    @Test
    fun everyPartHasASmallPoolSoASecondTestIsNotTheSame() {
        kotlinx.coroutines.runBlocking {
            load()
            val sets = exerciseRepo.allRows().filter { it.topic.startsWith("cambridge_") }.groupBy { it.topic }
            assertEquals(
                setOf(
                    "cambridge_multiple_choice_cloze", "cambridge_open_cloze", "cambridge_word_formation", "cambridge_key_word_transformation", "cambridge_multiple_choice_text",
                    "cambridge_cross_text_matching", "cambridge_gapped_text", "cambridge_multiple_matching", "cambridge_essay", "cambridge_part_two",
                ),
                sets.keys,
            )
            assertTrue(sets.values.all { it.size >= 2 }, "each part needs at least 2 sets: ${sets.mapValues { it.value.size }}")
            val recordings = ListeningBundle.parse(File("../exams/cambridge-c1/content/listening/listening.json").readText()).passages.groupBy { it.taskType }
            assertEquals(4, recordings.size)
            assertTrue(recordings.values.all { it.size >= 2 }, "each listening part needs at least 2 recordings: ${recordings.mapValues { it.value.size }}")
        }
    }

    @Test
    fun aFinishedTestIsReportedOnTheCambridgeScaleOnlyWhenEveryPaperWasTaken() {
        kotlinx.coroutines.runBlocking {
            load()
            val s = service(partial = true)
            val session = s.start("u1", "cambridge_c1_advanced")
            // Reading and listening are answered (all wrongly) and writing is left empty; speaking is not taken.
            for (i in 0..2) {
                val start = s.startSection("u1", session.id, i)
                val answers = if (i == 1) emptyList() else start.parts.flatMapIndexed { p, part -> part.set.items.map { PlacementAnswer(p, it.id, listOf("zzz")) } }
                s.submit("u1", session.id, i, MockSubmit(answers))
            }
            val result = s.finish("u1", session.id)
            assertEquals("cambridge_c1_advanced", result.exam)
            assertTrue(result.scale.contains("Cambridge English Scale"), result.scale)
            assertEquals(null, result.overall, "writing and speaking were not taken, so there is no overall score")
            assertTrue(result.sections.isEmpty(), "the scale needs every paper, as the real exam does: ${result.sections}")
            assertEquals(56 + 2 + 30, result.total, "the test had 56 reading, 2 writing and 30 listening questions")
            assertTrue(result.notes.any { "not an official Cambridge score" in it })
        }
    }

    @Test
    fun theReportNamesTheGradeAndKeepsTheLevelEmptyUnder160() {
        val b2 = app.examelon.shared.level.SkillEstimate(55, app.examelon.shared.level.Cefr.B2)
        val b1 = app.examelon.shared.level.SkillEstimate(40, app.examelon.shared.level.Cefr.B1)
        fun skills(e: app.examelon.shared.level.SkillEstimate) = mapOf("reading" to e, "writing" to e, "listening" to e, "fluency" to e)
        val pass = CambridgeC1Mock.report(skills(b2)).overall!!
        assertEquals("Level B2", pass.grade)
        assertEquals("B2", pass.cefr)
        val weak = CambridgeC1Mock.report(skills(b1)).overall!!
        assertEquals("Below B2", weak.grade)
        assertEquals("Below 160", weak.best)
        assertEquals("", weak.cefr)
        assertEquals(5, CambridgeC1Mock.report(skills(b2)).sections.size, "reading, use of english, writing, listening and speaking")
    }
}
