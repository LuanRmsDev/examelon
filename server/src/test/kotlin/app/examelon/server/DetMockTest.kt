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
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.domain.mock.det.DetMock
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.domain.speaking.SpeakingBundle
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.server.domain.speaking.StoredPrompt
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.SpeakingTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.SkillEstimate
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** The Duolingo English Test mock test built from the real content files in git (`exams/det/` and the shared files tagged `det`), not from fakes. */
class DetMockTest {
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = Instant.parse("2026-12-17T10:00:00Z")
    }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val listeningRepo = JdbcListeningRepository(db)
    private val speakingRepo = JdbcSpeakingRepository(db)
    private val speaking = SpeakingService(speakingRepo, Transcriber { "I can see a quiet place with some books and a sofa near a big bright window" }, java.util.concurrent.Semaphore(2))
    private var ids = 0
    private val rate = 16_000
    private val wav = WavAudio(ShortArray(8 * rate) { (8000 * sin(2 * PI * 440 * it / rate)).toInt().toShort() }, rate).toWav()

    /** Shared topics the test draws from: only their sets tagged `det` are used. */
    private val sharedTopics = setOf("dictation", "short_opinion", "personal_response")

    private fun load() {
        val shared = File("../content/exercises").listFiles { f -> f.extension == "json" }.orEmpty().flatMap { ExerciseBundle.parse(it.readText()).sets }.filter { it.topic in sharedTopics }
        val own = File("../exams/det/content/exercises").listFiles { f -> f.extension == "json" }.orEmpty().flatMap { ExerciseBundle.parse(it.readText()).sets }
        for (f in shared + own) {
            exerciseRepo.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title, f.topic, f.level, f.exams, f.instructions, f.passage, f.timeLimitSec, f.items, "published"))
        }
        for (dir in listOf("listening", "photographs")) {
            val bundle = ListeningBundle.parse(File("../exams/det/content/$dir/listening.json").readText())
            bundle.storedPassages(imageKey = { p -> p.image?.let { "listening/images/$it" } }) { "audio/${it.id}.m4a" }.forEach(listeningRepo::savePassage)
            bundle.storedQuestions().forEach(listeningRepo::saveQuestion)
        }
        for (file in File("../content/speaking").listFiles { f -> f.extension == "json" }.orEmpty()) for (p in SpeakingBundle.parse(file.readText()).prompts) {
            if ("det" !in p.exams) continue
            speakingRepo.savePrompt(StoredPrompt(p.id, requireNotNull(SpeakingTask.fromWire(p.task)), p.title, p.text, p.level, p.exams, p.prepSeconds, p.responseSeconds, "published", p.answers))
        }
    }

    private fun service() = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(DetMock), JdbcMockRepository(db),
        ResultsService(JdbcResultsRepository(db), { clock.instant() }), PlanService(JdbcPlanRepository(db), clock), null, clock, Random(7), { "det-${ids++}" },
        speaking = speaking, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
    )

    private fun byTask(vararg starts: MockSectionStart) =
        starts.flatMap { it.parts }.groupBy { it.task }.mapValues { (_, parts) -> parts.sumOf { it.set.items.size } }

    /** Opens a section, sends no answers to both stages, and returns what each stage handed out. */
    private suspend fun takeEmpty(s: MockTestService, session: String, index: Int): List<MockSectionStart> {
        val first = s.startSection("u1", session, index)
        val second = s.submit("u1", session, index, MockSubmit(emptyList())).next
        second?.let { s.submit("u1", session, index, MockSubmit(emptyList())) }
        return listOfNotNull(first, second)
    }

    @Test
    fun theExamIsOfferedWithTheContentInGit() { runBlocking {
        load()
        val exam = service().exams().exams.single()
        assertTrue(exam.available, exam.note.orEmpty())
    } }

    @Test
    fun everySectionHasTheRealQuestionTypesAndCounts() { runBlocking {
        load()
        val s = service()
        val session = s.start("u1", "det")
        assertEquals(listOf("reading", "listening", "writing", "speaking"), session.sections.map { it.skill })
        assertEquals(listOf(false, true, true, false), session.sections.map { it.playsVary }, "listening turns and silent photos play differently from their section")
        assertTrue(session.sections.all { it.timedQuestions }, "every section has questions with their own time")

        val reading = takeEmpty(s, session.id, 0)
        assertEquals(2, reading.size, "reading adapts after its first stage")
        assertEquals(
            mapOf("Read and Select" to 16, "Fill in the Blanks" to 8, "Read and Complete" to 4, "Interactive Reading" to 12),
            byTask(*reading.toTypedArray()),
        )
        val interactive = reading.flatMap { it.parts }.filter { it.task == "Interactive Reading" }
        assertTrue(interactive.all { it.set.passage != null && it.set.items.size == 6 && it.partSeconds == 450 }, "two whole passages of six questions")
        assertTrue(reading.flatMap { it.parts }.filter { it.task == "Read and Select" }.all { it.itemSeconds == 5 })

        val listening = takeEmpty(s, session.id, 1)
        assertEquals(mapOf("Listen and Type" to 7, "Interactive Listening" to 18), byTask(*listening.toTypedArray()))
        assertTrue(listening.flatMap { it.parts }.filter { it.task == "Listen and Type" }.all { "up to 3 times" in it.set.instructions }, "the test's rule, not the practice set's")
        val scenarios = listening.flatMap { it.parts }.filter { it.task == "Interactive Listening" }
        assertEquals(2, scenarios.size, "one scenario per stage")
        assertTrue(scenarios.all { it.feedback && it.set.passage == null }, "turns are marked as they go and the transcript is never sent")
        val (summaries, lines) = scenarios.flatMap { it.set.items }.partition { it.engine == ExerciseEngine.WRITTEN_RESPONSE }
        assertTrue(lines.all { it.audioUrl?.startsWith("https://cdn.test/") == true }, "each question has the recording (its line is timed by the audio build)")
        assertTrue(summaries.size == 2 && summaries.all { it.audioUrl == null }, "the summary is written from memory")

        val writing = takeEmpty(s, session.id, 2)
        assertEquals(mapOf("Write About the Photo" to 3, "Interactive Writing" to 2, "Writing Sample" to 1), byTask(*writing.toTypedArray()))
        val photos = writing.flatMap { it.parts }.filter { it.task == "Write About the Photo" }
        assertTrue(photos.all { p -> p.audioPlays == 0 && p.set.items.all { it.imageUrl?.startsWith("https://cdn.test/listening/images/") == true } }, "a photo, and nothing to play")
        assertEquals(3, photos.flatMap { p -> p.set.items.map { it.imageUrl } }.toSet().size, "three different photos")

        val speakingItems = s.startSection("u1", session.id, 3).speaking
        assertEquals(1 + 1 + 7 + 1, speakingItems.size)
        assertEquals("photo", speakingItems.first().kind)
        assertNotNull(speakingItems.first().imageUrl)
        assertEquals(listOf(90 to 20, 90 to 20), speakingItems.take(2).map { it.seconds to it.prepSeconds })
        assertEquals(List(7) { 35 }, speakingItems.subList(2, 9).map { it.seconds })
        assertEquals(120 to 30, speakingItems.last().seconds to speakingItems.last().prepSeconds, "the Sample stops at the two minutes one recording holds")
    } }

    @Test
    fun aWholeTestIsReportedOnTheDetScaleWithTheCombinedSubscores() { runBlocking {
        load()
        val s = service()
        val session = s.start("u1", "det")
        for (i in 0..2) {
            var start: MockSectionStart? = s.startSection("u1", session.id, i)
            while (start != null) {
                val answers = start.parts.flatMapIndexed { p, part -> part.set.items.map { PlacementAnswer(p, it.id, listOf("zzz")) } }
                start = s.submit("u1", session.id, i, MockSubmit(answers)).next
            }
        }
        val items = s.startSection("u1", session.id, 3).speaking
        for (i in items.indices) s.speak("u1", session.id, i, wav)
        val result = s.finish("u1", session.id)
        assertEquals("det", result.exam)
        assertTrue("10 to 160" in result.scale, result.scale)
        assertNotNull(result.overall)
        assertEquals(
            listOf("Listening", "Speaking", "Reading", "Writing", "Comprehension (reading and listening)", "Conversation (speaking and listening)", "Literacy (reading and writing)", "Production (speaking and writing)"),
            result.sections.map { it.label },
        )
        assertTrue(result.notes.any { "not an official Duolingo English Test score" in it })
    } }

    @Test
    fun theReportUsesTheOfficialLabelsAndRanges() {
        fun skills(e: SkillEstimate) = mapOf("reading" to e, "writing" to e, "listening" to e, "fluency" to e)
        val a1 = DetMock.report(skills(SkillEstimate(5, Cefr.A1))).overall!!
        assertEquals("A1–A2", a1.cefr)
        val c1 = DetMock.report(skills(SkillEstimate(Cefr.C1.start + 5, Cefr.C1))).overall!!
        assertEquals("C1", c1.cefr)
        assertTrue(c1.best.toInt() in 130..155 && c1.low.toInt() == c1.best.toInt() - 10, c1.toString())
        assertEquals(null, DetMock.report(mapOf("reading" to SkillEstimate(50, Cefr.B2))).overall, "every skill is needed for a score")
    }

    @Test
    fun everyTaskHasAPoolSoASecondTestIsNotTheSame() {
        load()
        val own = exerciseRepo.allRows().filter { it.topic.startsWith("det_") }.groupBy { it.topic }.mapValues { (_, rows) -> rows.map { it.level }.toSet() }
        assertEquals(setOf("det_read_and_select", "det_fill_in_the_blanks", "det_read_and_complete", "det_interactive_reading", "det_interactive_writing"), own.keys)
        // Reading adapts, so its tasks need every level for both stages; Writing does not.
        assertTrue(own.filterKeys { it != "det_interactive_writing" }.values.all { it.containsAll(listOf("A2", "B1", "B2", "C1")) }, "every level, for both stages: $own")
        val recordings = listeningRepo.allPassages().groupBy { it.taskType }
        assertTrue(recordings.getValue("det_scenario").size >= 4 && recordings.getValue("det_photo").size >= 6, recordings.mapValues { it.value.size }.toString())
    }
}
