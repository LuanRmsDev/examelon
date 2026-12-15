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
import app.examelon.server.domain.mock.toeic.ToeicMock
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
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
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The TOEIC mock test built from the real content files in git (`exams/toeic-lr/` and the shared content tagged for it), not from fakes. */
class ToeicMockTest {
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = Instant.parse("2026-12-14T10:00:00Z")
    }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val listeningRepo = JdbcListeningRepository(db)
    private var ids = 0

    private fun load(withPhotographs: Boolean = true) {
        val folders = listOf(File("../content/exercises"), File("../exams/toeic-lr/content/exercises"))
        for (file in folders.flatMap { it.listFiles { f -> f.extension == "json" }.orEmpty().toList() }) for (f in ExerciseBundle.parse(file.readText()).sets) {
            exerciseRepo.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title, f.topic, f.level, f.exams, f.instructions, f.passage, f.timeLimitSec, f.items, "published"))
        }
        val bundle = ListeningBundle(listOf("listening", "photographs").flatMap { ListeningBundle.parse(File("../exams/toeic-lr/content/$it/listening.json").readText()).passages }, emptyList())
        val kept = ListeningBundle(bundle.passages.filter { withPhotographs || it.taskType != "toeic_photographs" }, emptyList())
        kept.storedPassages(imageKey = { it.image?.let { name -> "listening/images/$name" } }) { "audio/${it.id}.m4a" }.forEach(listeningRepo::savePassage)
        kept.storedQuestions().forEach(listeningRepo::saveQuestion)
    }

    private fun service(partial: Boolean) = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(ToeicMock), JdbcMockRepository(db),
        ResultsService(JdbcResultsRepository(db), { clock.instant() }), PlanService(JdbcPlanRepository(db), clock), null, clock, Random(5), { "toeic-${ids++}" },
        allowPartial = partial, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
    )

    private fun byTask(start: MockSectionStart) = start.parts.groupBy { it.task }.mapValues { (_, parts) -> parts.sumOf { it.set.items.size } }

    @Test
    fun everyPhotographHasItsFileItsLicenseRowAndAPracticeTest() {
        val folder = File("../exams/toeic-lr/content/photographs")
        val bundle = ListeningBundle.parse(File(folder, "listening.json").readText())
        val photos = bundle.passages.filter { it.taskType == "toeic_photographs" }
        assertTrue(photos.size >= 50, "Part 1 needs a pool of at least 50 pictures, has ${photos.size}")
        val sources = File(folder, "images/SOURCES.md").readText()
        for (p in photos) {
            val image = requireNotNull(p.image) { "${p.id} has no picture" }
            val file = File(folder, "images/$image")
            assertTrue(file.isFile && file.length() in 1_000..600_000, "$image is missing or the wrong size")
            assertTrue("`$image`" in sources && sources.lineSequence().first { "`$image`" in it }.contains("| CC0 |"), "$image has no CC0 row in SOURCES.md")
        }
        assertEquals(photos.size, photos.map { it.image }.toSet().size, "a picture is used by one recording only")
        val used = bundle.tests.flatMap { t -> t.parts.map { it.passageId } }
        assertEquals(photos.map { it.id }.toSet(), used.toSet(), "every photograph is in a practice test")
        assertTrue(bundle.tests.all { it.exam == "toeic_lr" })
    }

    @Test
    fun withoutPhotographsTheExamIsNotOfferedAndSaysWhy() {
        kotlinx.coroutines.runBlocking {
            load(withPhotographs = false)
            val exam = service(partial = false).exams().exams.single()
            assertTrue(!exam.available)
            assertTrue("Part 1: Photographs" in exam.note.orEmpty(), exam.note.orEmpty())
            assertTrue(listOf("Part 2", "Part 3", "Part 4", "Part 5", "Part 6", "Part 7").none { it in exam.note.orEmpty() }, "only Photographs is missing: ${exam.note}")
        }
    }

    @Test
    fun theTestHasTheRealPartsAndSizesAndOnlyContentWrittenForIt() {
        kotlinx.coroutines.runBlocking {
            load()
            val s = service(partial = true)
            val session = s.start("u1", "toeic_lr")
            assertEquals(listOf(45 * 60, 75 * 60), session.sections.map { it.seconds })

            val listening = s.startSection("u1", session.id, 0)
            assertEquals(mapOf("Part 1: Photographs" to 6, "Part 2: Question-Response" to 25, "Part 3: Conversations" to 39, "Part 4: Talks" to 30), byTask(listening))
            assertTrue(listening.parts.flatMap { it.set.items }.all { it.audioUrl?.startsWith("https://cdn.test/audio/") == true })
            assertTrue(listening.parts.all { it.set.passage == null }, "a recording's transcript is never sent")
            val photos = listening.parts.filter { it.task.startsWith("Part 1") }.flatMap { it.set.items }
            assertTrue(photos.all { it.imageUrl?.startsWith("https://cdn.test/listening/images/") == true && !it.imageAlt.isNullOrBlank() }, "Part 1 shows a picture with its description")
            assertTrue(listening.parts.filter { !it.task.startsWith("Part 1") }.flatMap { it.set.items }.all { it.imageUrl == null })
            assertEquals(1, listening.stages, "TOEIC is not adaptive")
            s.submit("u1", session.id, 0, MockSubmit(emptyList()))

            val reading = s.startSection("u1", session.id, 1)
            assertEquals(
                mapOf("Part 5: Incomplete Sentences" to 30, "Part 6: Text Completion" to 16, "Part 7: Single Passages" to 29, "Part 7: Multiple Passages" to 25),
                byTask(reading),
            )
            val sets = reading.parts.map { it.set.summary.id }
            assertEquals(sets.size, sets.toSet().size, "no set is used twice in a test")
            for (part in reading.parts) {
                val stored = exerciseRepo.set(part.set.summary.id)!!
                assertTrue("toeic_lr" in stored.exams || stored.topic == "toeic_multiple_passages", "${stored.id} was not written for this exam")
                assertTrue(part.set.items.all { it.engine == app.examelon.shared.api.ExerciseEngine.MULTIPLE_CHOICE }, "TOEIC has only multiple choice")
            }
        }
    }

    @Test
    fun aFinishedTestGivesScoresOnTheToeicScale() {
        kotlinx.coroutines.runBlocking {
            load()
            val s = service(partial = true)
            val session = s.start("u1", "toeic_lr")
            for (i in 0..1) {
                val start = s.startSection("u1", session.id, i)
                val answers = start.parts.flatMapIndexed { p, part -> part.set.items.map { PlacementAnswer(p, it.id, listOf("a")) } }
                s.submit("u1", session.id, i, MockSubmit(answers))
            }
            val result = s.finish("u1", session.id)
            assertEquals("toeic_lr", result.exam)
            val total = assertNotNull(result.overall).best.toInt()
            val parts = result.sections.associate { it.label to it.best.toInt() }
            assertEquals(setOf("Listening", "Reading"), parts.keys)
            assertTrue(parts.values.all { it in 5..495 && it % 5 == 0 }, "$parts")
            assertEquals(parts.values.sum(), total)
            assertEquals(total.toString(), result.result.examScore)
            assertTrue(result.scale.contains("10 to 990"))
        }
    }
}
