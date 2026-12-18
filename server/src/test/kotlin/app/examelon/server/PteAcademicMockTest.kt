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
import app.examelon.server.domain.listenrepeat.Clip
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.domain.mock.pte.PteAcademicMock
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

/**
 * The PTE Academic mock test built from the real content files in git (`exams/pte-academic/` and the shared files tagged
 * `pte_academic`), not from fakes. Only Repeat Sentence uses made-up clips: the Listen & Repeat catalog is not in git.
 */
class PteAcademicMockTest {
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = Instant.parse("2026-12-17T10:00:00Z")
    }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val listeningRepo = JdbcListeningRepository(db)
    private val speakingRepo = JdbcSpeakingRepository(db)
    private val heard = "The chart shows that walking is the most common way and the bus is second while the train is the least common at eight percent"
    private val speaking = SpeakingService(speakingRepo, Transcriber { heard }, java.util.concurrent.Semaphore(2))
    private val catalog = ClipCatalog((1..12).map { n -> Clip("clip-$n", (1..n + 3).joinToString(" ") { "word$it" }, "us", 3000, "test", "src-$n", voice = "synthetic") })
    private val speech = ListenRepeatService(catalog, Transcriber { heard }, java.util.concurrent.Semaphore(2))
    private val results = ResultsService(JdbcResultsRepository(db), { clock.instant() })
    private var ids = 0
    private val rate = 16_000
    private val wav = WavAudio(ShortArray(8 * rate) { (8000 * sin(2 * PI * 440 * it / rate)).toInt().toShort() }, rate).toWav()

    /** Shared topics the test draws from: only their sets tagged `pte_academic` are used. */
    private val sharedTopics = setOf("dictation", "opinion_essay", "discussion_essay", "academic_texts")

    private fun load() {
        val shared = File("../content/exercises").listFiles { f -> f.extension == "json" }.orEmpty().flatMap { ExerciseBundle.parse(it.readText()).sets }.filter { it.topic in sharedTopics }
        val own = File("../exams/pte-academic/content/exercises").listFiles { f -> f.extension == "json" }.orEmpty().flatMap { ExerciseBundle.parse(it.readText()).sets }
        for (f in shared + own) {
            exerciseRepo.saveSet(StoredSet(f.id, requireNotNull(ExerciseSkill.fromWire(f.skill)), f.title, f.topic, f.level, f.exams, f.instructions, f.passage, f.timeLimitSec, f.items, "published"))
        }
        for (dir in listOf("listening", "images")) {
            val bundle = ListeningBundle.parse(File("../exams/pte-academic/content/$dir/listening.json").readText())
            bundle.storedPassages(imageKey = { p -> p.image?.let { "listening/images/$it" } }) { "audio/${it.id}.m4a" }.forEach(listeningRepo::savePassage)
            bundle.storedQuestions().forEach(listeningRepo::saveQuestion)
        }
        val speakingFiles = File("../content/speaking").listFiles { f -> f.extension == "json" }.orEmpty().toList() +
            File("../exams/pte-academic/content/speaking").listFiles { f -> f.extension == "json" }.orEmpty()
        for (file in speakingFiles) for (p in SpeakingBundle.parse(file.readText()).prompts) {
            if ("pte_academic" !in p.exams) continue
            speakingRepo.savePrompt(StoredPrompt(p.id, requireNotNull(SpeakingTask.fromWire(p.task)), p.title, p.text, p.level, p.exams, p.prepSeconds, p.responseSeconds, "published", p.answers))
        }
    }

    private fun service() = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(PteAcademicMock), JdbcMockRepository(db),
        results, PlanService(JdbcPlanRepository(db), clock), null, clock, Random(11), { "pte-${ids++}" },
        clips = catalog, speech = speech, speaking = speaking, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
    )

    private fun byTask(start: MockSectionStart) = start.parts.groupBy { it.task }.mapValues { (_, parts) -> parts.sumOf { it.set.items.size } }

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
        val session = s.start("u1", "pte_academic")
        assertEquals(listOf("speaking", "writing", "reading", "listening"), session.sections.map { it.skill })

        val speakingItems = s.startSection("u1", session.id, 0).speaking
        assertEquals(6 + 10 + 5 + 2 + 5 + 2 + 2, speakingItems.size)
        assertEquals(List(6) { "interview" } + List(10) { "repeat" } + List(5) { "photo" } + List(9) { "listen" } + List(2) { "interview" }, speakingItems.map { it.kind })
        val (photos, recordings) = speakingItems.subList(16, 21) to speakingItems.subList(21, 30)
        assertTrue(photos.all { it.imageUrl?.startsWith("https://cdn.test/listening/images/") == true && it.seconds == 40 && it.prepSeconds == 25 }, "a chart, 25 s to study it, 40 s to describe it")
        assertEquals(5, photos.map { it.imageUrl }.toSet().size, "five different pictures")
        assertTrue(recordings.all { it.kind == "listen" && it.audioUrl?.startsWith("https://cdn.test/audio/pte-") == true }, "lectures, questions and discussions are heard, not read")
        assertEquals(listOf(40, 40, 10, 10, 10, 10, 10, 120, 120), recordings.map { it.seconds })
        assertEquals(listOf(10, 10, 0, 0, 0, 0, 0, 10, 10), recordings.map { it.prepSeconds }, "Answer Short Question records as soon as the question ends")
        assertTrue(speakingItems.filter { it.kind != "repeat" }.all { it.instructions != null }, "each task says what to do; a sentence to repeat keeps the app's own line")
        assertTrue(speakingItems.take(6).all { it.instructions!!.startsWith("Read the text aloud") })
        val academic = speaking.examPrompts(SpeakingTask.READ_ALOUD, "pte_academic").filter { it.level in setOf("B2", "C1") }.map { it.text }.toSet()
        assertTrue(speakingItems.take(6).all { it.prompt in academic }, "Read Aloud texts are B2 and C1: PTE's are academic")
        val situations = speakingItems.takeLast(2)
        assertTrue(situations.all { it.kind == "interview" && it.prompt != null && it.seconds == 40 && it.prepSeconds == 10 })
        s.submit("u1", session.id, 0, MockSubmit(emptyList()))

        val writing = s.startSection("u1", session.id, 1)
        assertEquals(mapOf("Summarize Written Text" to 2, "Write Essay" to 1), byTask(writing))
        assertTrue(writing.parts.all { it.itemSeconds in setOf(600, 1200) })
        val essay = writing.parts.single { it.task == "Write Essay" }.set.items.single()
        assertEquals(200 to 300, essay.minWords to essay.maxWords, "the exam's length, not the shared set's")
        s.submit("u1", session.id, 1, MockSubmit(emptyList()))

        val reading = s.startSection("u1", session.id, 2)
        assertEquals(
            mapOf("Reading and Writing: Fill in the Blanks" to 20, "Multiple Choice, Multiple Answers" to 2, "Reorder Paragraphs" to 2, "Fill in the Blanks" to 4, "Multiple Choice, Single Answer" to 2),
            byTask(reading),
        )
        assertEquals(5, reading.parts.count { it.task == "Reading and Writing: Fill in the Blanks" }, "five texts of four gaps")
        assertTrue(reading.parts.filter { it.task == "Reorder Paragraphs" }.all { p -> p.set.items.single().maxScore == p.set.items.single().options.size - 1 }, "a point per pair")
        s.submit("u1", session.id, 2, MockSubmit(emptyList()))

        val listening = s.startSection("u1", session.id, 3)
        assertEquals(
            mapOf(
                "Summarize Spoken Text" to 1, "Multiple Choice, Multiple Answers" to 2, "Fill in the Blanks" to 2, "Highlight Correct Summary" to 2,
                "Multiple Choice, Single Answer" to 2, "Select Missing Word" to 1, "Highlight Incorrect Words" to 2, "Write from Dictation" to 3,
            ),
            byTask(listening),
        )
        val words = listening.parts.filter { it.task == "Highlight Incorrect Words" }.flatMap { it.set.items }
        assertTrue(words.all { it.engine == ExerciseEngine.SELECT_WORDS && it.audioUrl != null })
        val sst = listening.parts.filter { it.task == "Summarize Spoken Text" }.single().set.items.single()
        assertTrue(sst.audioUrl != null, "the summary is written about a recording the learner hears")
        assertEquals(50 to 70, sst.minWords to sst.maxWords, "shown and scored with the exam's length")
        assertTrue(listening.parts.all { it.set.passage == null }, "no transcript is sent before the answers")
    } }

    @Test
    fun aWholeTestIsReportedOnThePteScaleWithTheFourSkills() { runBlocking {
        load()
        val s = service()
        val session = s.start("u1", "pte_academic")
        val items = s.startSection("u1", session.id, 0).speaking
        for (i in items.indices) runCatching { s.speak("u1", session.id, i, wav) }
        s.submit("u1", session.id, 0, MockSubmit(emptyList()))
        for (i in 1..3) {
            val start = s.startSection("u1", session.id, i)
            val answers = start.parts.flatMapIndexed { p, part -> part.set.items.map { PlacementAnswer(p, it.id, listOf("1")) } }
            s.submit("u1", session.id, i, MockSubmit(answers))
        }
        val result = s.finish("u1", session.id)
        assertEquals("pte_academic", result.exam)
        assertTrue("10 to 90" in result.scale, result.scale)
        assertNotNull(result.overall)
        assertEquals(listOf("Listening", "Reading", "Speaking", "Writing"), result.sections.map { it.label })
        assertTrue(result.notes.any { "not an official PTE Academic score" in it })
        assertEquals(65 - 5 + 20, result.total, "the 65 questions, each counted once, with each gap of the five fill-in texts counted on its own")
        val spoken = results.review("u1", result.result.id).questions.mapNotNull { it.speaking }
        assertEquals("Read Aloud", spoken.first().title)
        assertTrue(spoken.filter { it.kind == "interview" && it.recorded }.all { it.referenceText.isNotBlank() }, "the text read or the question answered")
        assertTrue(spoken.filter { it.kind == "listen" }.all { it.referenceText.isNotBlank() }, "what the recording said")
    } }

    @Test
    fun theReportUsesPearsonsAlignment() {
        fun skills(e: SkillEstimate) = mapOf("reading" to e, "writing" to e, "listening" to e, "fluency" to e)
        val low = PteAcademicMock.report(skills(SkillEstimate(5, Cefr.A1))).overall!!
        assertEquals("below A2", low.cefr)
        val c1 = PteAcademicMock.report(skills(SkillEstimate(Cefr.C1.start, Cefr.C1))).overall!!
        assertEquals("C1", c1.cefr)
        assertEquals("76", c1.best)
        assertEquals(null, PteAcademicMock.report(mapOf("reading" to SkillEstimate(50, Cefr.B2))).overall, "every skill is needed for a score")
    }

    @Test
    fun everyTaskHasAPoolSoASecondTestIsNotTheSame() {
        load()
        val own = exerciseRepo.allRows().filter { it.topic.startsWith("pte_") }.groupBy { it.topic }.mapValues { it.value.size }
        assertEquals(
            mapOf("pte_rw_fill_in_the_blanks" to 15, "pte_reading_multiple_answers" to 8, "pte_reorder_paragraphs" to 8, "pte_fill_in_the_blanks" to 12, "pte_summarize_written_text" to 8),
            own,
        )
        val recordings = listeningRepo.allPassages().groupBy { it.taskType }.mapValues { it.value.size }
        val needed = mapOf(
            "pte_describe_image" to 15, "pte_retell_lecture" to 8, "pte_group_discussion" to 6, "pte_short_question" to 20, "pte_spoken_text" to 4,
            "pte_listening_multiple" to 8, "pte_listening_gaps" to 8, "pte_correct_summary" to 8, "pte_listening_single" to 8, "pte_missing_word" to 5, "pte_incorrect_words" to 8,
        )
        assertTrue(needed.all { (k, n) -> (recordings[k] ?: 0) >= n }, recordings.toString())
    }
}
