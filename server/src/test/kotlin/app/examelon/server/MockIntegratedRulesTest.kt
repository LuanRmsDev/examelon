package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.data.jdbc.JdbcMockRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.data.jdbc.JdbcSpeakingRepository
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.listening.StoredPassage
import app.examelon.server.domain.listening.StoredQuestion
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.mock.MockExamDefinition
import app.examelon.server.domain.mock.MockScoreReport
import app.examelon.server.domain.mock.MockTestService
import app.examelon.server.domain.mock.TaskSource
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.TranscriptSegment
import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.SkillEstimate
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * The rules for integrated questions (written for PTE Academic, but any exam may use them), on a small exam made up for the test: a
 * spoken answer to a recording, marked against the key written with it, that also counts toward Listening; a select-words question
 * that also counts toward Reading; and the totals, which count an integrated question once.
 */
class MockIntegratedRulesTest {
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = Instant.parse("2026-12-17T10:00:00Z")
    }

    private object IntegratedMock : MockExamDefinition {
        override val differences = listOf("A test exam.")
        private val levels = listOf("B1")
        override val profile = ExamProfile(
            "integrated_exam", "Integrated", "2026-12",
            listOf(
                ExamSection(
                    "speaking", "Speaking", 300, audioPlays = 1,
                    tasks = listOf(
                        ExamTask("short_question", "Short question", 1, levels, itemSeconds = 10, listenFirst = true, speakingTask = "short_answer", alsoCounts = "listening", instructions = "Answer in a word."),
                        ExamTask("lecture", "Lecture", 1, levels, itemSeconds = 40, prepSeconds = 10, listenFirst = true, speakingTask = "retell", alsoCounts = "listening"),
                    ),
                ),
                ExamSection("listening", "Listening", 300, audioPlays = 1, tasks = listOf(ExamTask("wrong_words", "Wrong words", 1, levels, alsoCounts = "reading"))),
            ),
        )
        override val sources = mapOf(
            "short_question" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("int_question")),
            "lecture" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("int_lecture")),
            "wrong_words" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("int_words")),
        )
        override fun report(skills: Map<String, SkillEstimate>) = MockScoreReport("Integrated", null, emptyList(), emptyList())
    }

    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val listeningRepo = JdbcListeningRepository(db)
    private var heard = "a thermometer"
    private val speaking = SpeakingService(JdbcSpeakingRepository(db), Transcriber { heard }, java.util.concurrent.Semaphore(2))
    private var ids = 0
    private val results = ResultsService(JdbcResultsRepository(db), { clock.instant() })
    private val service = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(IntegratedMock), JdbcMockRepository(db),
        results, PlanService(JdbcPlanRepository(db), clock), null, clock, Random(1), { "int-${ids++}" },
        speaking = speaking, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
    )
    private val rate = 16_000
    private val wav = WavAudio(ShortArray(8 * rate) { (8000 * sin(2 * PI * 440 * it / rate)).toInt().toShort() }, rate).toWav()
    private val shown = "The museum opens at nine on Tuesday and closes at six."

    private fun recording(id: String, topic: String, text: String, ms: Int, question: StoredQuestion) {
        listeningRepo.savePassage(StoredPassage(id, topic, id, "US", "B1", emptyList(), listOf(TranscriptSegment(0, ms, text)), "audio/$id.m4a", ms, "published"))
        listeningRepo.saveQuestion(question)
    }

    private fun content() {
        recording(
            "q-1", "int_question", "What do you call the instrument that measures temperature?", 4000,
            StoredQuestion("q-1-a", "q-1", 1, ListeningEngine.FILL_BLANKS, "Answer the question.", emptyList(), emptyList(), 1, AnswerKey(correct = listOf("thermometer"), slots = listOf(listOf("thermometer"))), "E", Evidence(0, 4000), 1),
        )
        recording(
            "lec-1", "int_lecture", "Bees carry pollen between flowers. Without them many crops would fail.", 60_000,
            StoredQuestion(
                "lec-1-a", "lec-1", 1, ListeningEngine.WRITTEN_RESPONSE, "Retell the lecture.", emptyList(), emptyList(), 1,
                AnswerKey(correct = listOf("Bees carry pollen :: pollen|pollinate", "Crops depend on them :: crops|harvest")), "E", Evidence(0, 60_000), 1,
            ),
        )
        // Heard: "The museum opens at ten on Monday and closes at six." Shown with "nine" (word 4) and "Tuesday" (word 6) changed.
        recording(
            "w-1", "int_words", "The museum opens at ten on Monday and closes at six.", 5000,
            StoredQuestion("w-1-a", "w-1", 1, ListeningEngine.SELECT_WORDS, shown, emptyList(), emptyList(), 0, AnswerKey(correct = listOf("4", "6")), "E", Evidence(0, 5000), 2),
        )
    }

    @Test
    fun aRecordingQuestionPlaysItsAudioThenRecordsWithTheTasksTimes() { runBlocking {
        content()
        val session = service.start("u1", "integrated_exam")
        val (question, lecture) = service.startSection("u1", session.id, 0).speaking
        assertEquals("listen", question.kind)
        assertEquals("https://cdn.test/audio/q-1.m4a", question.audioUrl)
        assertEquals(4000, question.durationMs, "the app waits for the recording to end before the microphone opens")
        assertEquals(10 to 0, question.seconds to question.prepSeconds, "recording starts as soon as the question ends")
        assertEquals("Answer in a word.", question.prompt, "the task's instructions; the question itself is only heard")
        assertEquals("listen", lecture.kind)
        assertEquals(40 to 10, lecture.seconds to lecture.prepSeconds)
        assertNull(lecture.imageUrl)
    } }

    @Test
    fun aSpokenAnswerIsMarkedAgainstTheRecordingsKeyAndAlsoCountsTowardListening() { runBlocking {
        content()
        val session = service.start("u1", "integrated_exam")
        service.startSection("u1", session.id, 0)
        heard = "I think it is a thermometer"
        service.speak("u1", session.id, 0, wav)
        heard = "The lecture said that bees carry pollen from flower to flower and that many crops need them for a good harvest every year"
        service.speak("u1", session.id, 1, wav)
        service.submit("u1", session.id, 0, MockSubmit(emptyList()))
        service.startSection("u1", session.id, 1)
        service.submit("u1", session.id, 1, MockSubmit(emptyList()))
        val result = service.finish("u1", session.id)
        val skills = result.result.skills.associateBy { it.skill }
        assertTrue("speaking" in skills, skills.keys.toString())
        assertTrue("listening" in skills, "the spoken answers count toward Listening too: ${skills.keys}")
        val review = results.review("u1", result.result.id)
        val spoken = review.questions.filter { it.speaking != null }
        assertTrue(spoken.first().speaking?.notes.orEmpty().any { "correct answer" in it }, spoken.first().speaking?.notes.toString())
        assertEquals("Bees carry pollen between flowers. Without them many crops would fail.", spoken[1].speaking?.referenceText, "the review shows what was said")
    } }

    @Test
    fun aSelectWordsQuestionScoresEachWordAndAlsoCountsTowardReadingOnceInTheTotals() { runBlocking {
        content()
        val session = service.start("u1", "integrated_exam")
        service.startSection("u1", session.id, 0)
        service.submit("u1", session.id, 0, MockSubmit(emptyList()))
        val item = service.startSection("u1", session.id, 1).parts.single().set.items.single()
        assertEquals(ExerciseEngine.SELECT_WORDS, item.engine)
        assertEquals(shown, item.prompt, "the transcript as shown, with the changed words")
        service.submit("u1", session.id, 1, MockSubmit(listOf(PlacementAnswer(0, item.id, listOf("4", "6", "9")))))
        val result = service.finish("u1", session.id)
        val skills = result.result.skills.map { it.skill }.toSet()
        assertTrue("listening" in skills && "reading" in skills, skills.toString())
        assertEquals(1 + 2, result.total, "one listening question and the two speaking questions; the Reading copy is not counted again")
        val review = results.review("u1", result.result.id)
        val words = review.questions.single { it.item?.engine == ExerciseEngine.SELECT_WORDS }
        assertEquals(1.0, words.earned, "two right, one wrong")
        assertEquals(2.0, words.max)
    } }
}
