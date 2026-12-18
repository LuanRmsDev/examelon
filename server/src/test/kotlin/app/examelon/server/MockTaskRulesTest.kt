package app.examelon.server

import app.examelon.server.core.InvalidInput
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
import app.examelon.server.domain.speaking.StoredPrompt
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.SpeakingTask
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
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * The per-task rules of a mock test (written for the Duolingo English Test, but any exam may use them), on a small exam made up for
 * the test: a conversation whose turns are marked as they go and play only their own line, a summary that counts toward Writing,
 * a photo that plays nothing, and speaking questions with a photo, preparation time and the exam's own answer length.
 */
class MockTaskRulesTest {
    private class MovingClock(var at: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = at
    }

    private object RulesMock : MockExamDefinition {
        override val differences = listOf("A test exam.")
        private val levels = listOf("B1")
        override val profile = ExamProfile(
            "rules_exam", "Rules", "2026-12",
            listOf(
                ExamSection(
                    "listening", "Listening", 600, audioPlays = 3,
                    tasks = listOf(
                        ExamTask("conversation", "Conversation", 3, levels, partSeconds = 465, audioPlays = ExamTask.UNLIMITED_PLAYS, writtenSkill = "writing", feedback = true, segments = true),
                    ),
                ),
                ExamSection("writing", "Writing", 300, listOf(ExamTask("photo_write", "Write about the photo", 1, levels, itemSeconds = 60, audioPlays = 0))),
                ExamSection(
                    "speaking", "Speaking", 300, audioPlays = 1,
                    tasks = listOf(
                        ExamTask("photo_speak", "Speak about the photo", 1, levels, itemSeconds = 90, prepSeconds = 20, photo = true),
                        ExamTask("topic", "Topic", 1, levels, itemSeconds = 180, prepSeconds = 30, speakingTask = "speak_topic"),
                    ),
                ),
            ),
        )
        override val sources = mapOf(
            "conversation" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("rules_conversation")),
            "photo_write" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("rules_photo")),
            "photo_speak" to TaskSource(listOf(ExerciseSkill.LISTEN_WRITE), setOf("rules_photo")),
        )
        override fun report(skills: Map<String, SkillEstimate>) = MockScoreReport("Rules", null, emptyList(), emptyList())
    }

    private val clock = MovingClock(Instant.parse("2026-12-17T10:00:00Z"))
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val exerciseRepo = JdbcExerciseRepository(db)
    private val listeningRepo = JdbcListeningRepository(db)
    private val speakingRepo = JdbcSpeakingRepository(db)
    private var heard = "I can see a busy market with people buying fruit and vegetables under bright umbrellas on a sunny morning in the town square"
    private val speaking = SpeakingService(speakingRepo, Transcriber { heard }, java.util.concurrent.Semaphore(2))
    private var ids = 0
    private val service = MockTestService(
        exerciseRepo, ExerciseService(exerciseRepo, audioUrlOf = { "/audio/$it" }), listOf(RulesMock), JdbcMockRepository(db),
        ResultsService(JdbcResultsRepository(db), { clock.instant() }), PlanService(JdbcPlanRepository(db), clock), null, clock, Random(1), { "rules-${ids++}" },
        speaking = speaking, listening = listeningRepo, cdnBaseUrl = "https://cdn.test",
    )

    private val rate = 16_000
    private val wav = WavAudio(ShortArray(8 * rate) { (8000 * sin(2 * PI * 440 * it / rate)).toInt().toShort() }, rate).toWav()

    private fun content() {
        listeningRepo.savePassage(StoredPassage(
            "conv-1", "rules_conversation", "At the library", "US", "B1", emptyList(),
            listOf(TranscriptSegment(0, 4000, "Narrator: you are at the library."), TranscriptSegment(4000, 7000, "Can I help you?"), TranscriptSegment(7000, 9000, "Thanks.")),
            "audio/conv-1.m4a", 9000, "published",
        ))
        listeningRepo.saveQuestion(StoredQuestion("conv-1-gap", "conv-1", 1, ListeningEngine.FILL_BLANKS, "You are at the ___.", emptyList(), emptyList(), 1, AnswerKey(slots = listOf(listOf("library"))), "E", Evidence(0, 4000), 1))
        listeningRepo.saveQuestion(StoredQuestion(
            "conv-1-turn", "conv-1", 2, ListeningEngine.MULTIPLE_CHOICE, "What do you say?", listOf(ChoiceOption("a", "Yes, I'm looking for a book."), ChoiceOption("b", "It's raining.")),
            emptyList(), 1, AnswerKey(correct = listOf("a")), "E", Evidence(4000, 7000), 1,
        ))
        listeningRepo.saveQuestion(StoredQuestion("conv-1-sum", "conv-1", 3, ListeningEngine.WRITTEN_RESPONSE, "Summarize the conversation.", emptyList(), emptyList(), 1, AnswerKey(slots = listOf(listOf("book"))), "E", Evidence(0, 9000), 1))
        for (n in 1..2) {
            listeningRepo.savePassage(StoredPassage("photo-$n", "rules_photo", "Photo $n", "US", "B1", emptyList(), listOf(TranscriptSegment(0, 1000, "Describe the photo.")), "audio/photo-$n.m4a", 1000, "published", "listening/images/photo-$n.jpg", "A market"))
            listeningRepo.saveQuestion(StoredQuestion("photo-$n-q", "photo-$n", 1, ListeningEngine.WRITTEN_RESPONSE, "Write about the photo.", emptyList(), emptyList(), 1, AnswerKey(), "E", Evidence(0, 1000), 1))
        }
        for (id in listOf("topic-a", "topic-b")) speakingRepo.savePrompt(StoredPrompt(id, SpeakingTask.SPEAK_TOPIC, "T", "Talk about a place you like.", "B1", listOf("rules_exam"), 15, 45, "published"))
        speakingRepo.savePrompt(StoredPrompt("topic-other", SpeakingTask.SPEAK_TOPIC, "T", "Not for this exam.", "B1", listOf("ielts_academic"), 15, 45, "published"))
    }

    @Test
    fun aConversationPlaysEachLineOnItsOwnMarksTurnsAsTheyGoAndTheSummaryCountsAsWriting() { runBlocking {
        content()
        val session = service.start("u1", "rules_exam")
        val start = service.startSection("u1", session.id, 0)
        val part = start.parts.single()
        assertEquals(465, part.partSeconds)
        assertEquals(99, part.audioPlays)
        assertTrue(part.feedback)
        val (gap, turn, summary) = part.set.items
        assertEquals(0 to 4000, gap.audioStartMs to gap.audioEndMs, "the gap plays the narrator's description")
        assertEquals(4000 to 7000, turn.audioStartMs to turn.audioEndMs, "a turn plays only its own line")
        assertNull(summary.audioUrl, "the summary is written without the recording")

        val checked = service.check("u1", session.id, 0, MockCheck(0, turn.id, listOf("b")))
        assertEquals(false, checked.correct)
        assertEquals(listOf("a"), checked.correctOptions, "the right line is shown once the choice is fixed")
        // A second try gives the first answer's result: the choice cannot be changed.
        assertEquals(false, service.check("u1", session.id, 0, MockCheck(0, turn.id, listOf("a"))).correct)
        assertFailsWith<InvalidInput> { service.check("u1", session.id, 0, MockCheck(0, gap.id, listOf("library"))) }

        service.submit("u1", session.id, 0, MockSubmit(listOf(
            PlacementAnswer(0, gap.id, listOf("library")),
            PlacementAnswer(0, turn.id, listOf("a")), // changed after marking: ignored
            PlacementAnswer(0, summary.id, listOf("The student asked the librarian for a book. She was helped to find it quickly.")),
        )))
        val review = service.finish("u1", session.id)
        val skills = review.result.skills.map { it.skill }.toSet()
        assertTrue("writing" in skills, "the summary counts toward Writing: $skills")
        assertTrue("listening" in skills)
        assertEquals(2, review.answered, "the gap and the summary; the turn stays wrong as it was marked")
    } }

    @Test
    fun aChoiceIsNotMarkedOnceTheSectionIsClosed() { runBlocking {
        content()
        val session = service.start("u1", "rules_exam")
        val turn = service.startSection("u1", session.id, 0).parts.single().set.items[1]
        clock.at = clock.at.plusSeconds(600 + 31)
        assertFailsWith<InvalidInput> { service.check("u1", session.id, 0, MockCheck(0, turn.id, listOf("a"))) }
    } }

    @Test
    fun aPhotoTaskShowsThePictureAndPlaysNothing() { runBlocking {
        content()
        val session = service.start("u1", "rules_exam")
        service.startSection("u1", session.id, 0).also { service.submit("u1", session.id, 0, MockSubmit(emptyList())) }
        val part = service.startSection("u1", session.id, 1).parts.single()
        assertEquals(60, part.itemSeconds)
        val item = part.set.items.single()
        assertNull(item.audioUrl)
        assertTrue(item.imageUrl?.startsWith("https://cdn.test/listening/images/photo-") == true)
    } }

    @Test
    fun speakingHasAPhotoAndThePromptsWrittenForTheExamWithTheExamsTimes() { runBlocking {
        content()
        val session = service.start("u1", "rules_exam")
        for (i in 0..1) { service.startSection("u1", session.id, i); service.submit("u1", session.id, i, MockSubmit(emptyList())) }
        val items = service.startSection("u1", session.id, 2).speaking
        val (photo, topic) = items
        assertEquals("photo", photo.kind)
        assertEquals(90 to 20, photo.seconds to photo.prepSeconds)
        assertTrue(photo.imageUrl?.startsWith("https://cdn.test/listening/images/") == true && photo.imageAlt == "A market")
        assertEquals("interview", topic.kind)
        assertEquals(120 to 30, topic.seconds to topic.prepSeconds, "three minutes asked, two the most one recording holds")
        assertEquals("Talk about a place you like.", topic.prompt, "only prompts written for the exam")

        service.speak("u1", session.id, 0, wav)
        service.speak("u1", session.id, 1, wav)
        val result = service.finish("u1", session.id)
        assertTrue(result.result.skills.any { it.skill == "speaking" }, result.result.skills.toString())
    } }

    @Test
    fun theExamIsOfferedOnlyWhenEveryNewTaskHasContent() { runBlocking {
        val before = service.exams().exams.single()
        assertTrue(!before.available)
        assertTrue("Speak about the photo" in before.note.orEmpty() && "Topic" in before.note.orEmpty(), before.note.orEmpty())
        content()
        assertTrue(service.exams().exams.single().available, service.exams().exams.single().note.orEmpty())
    } }
}
