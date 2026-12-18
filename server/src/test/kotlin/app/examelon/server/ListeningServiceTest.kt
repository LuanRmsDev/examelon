
package app.examelon.server

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.domain.listening.ListeningService
import app.examelon.server.domain.listening.StoredPart
import app.examelon.server.domain.listening.StoredPassage
import app.examelon.server.domain.listening.StoredQuestion
import app.examelon.server.domain.listening.StoredTest
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.AnswerSubmission
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.SubmitRequest
import app.examelon.shared.api.TranscriptSegment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** The listening rules without HTTP: the service on a real (in-memory) database. */
class ListeningServiceTest {
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)
        .also { Database.migrate(it) }
    private val repository = JdbcListeningRepository(db)
    private val service = ListeningService(repository, "https://cdn.example.com/")

    private fun passage(id: String, status: String) = StoredPassage(
        id, "listen_comprehension", "Title $id", "UK", "B2", emptyList(),
        listOf(TranscriptSegment(0, 4000, "SECRET TRANSCRIPT", "A")), "listening/audio/$id.mp3", 30_000, status,
    )

    private fun question(id: String, passageId: String) = StoredQuestion(
        id, passageId, 1, ListeningEngine.MULTIPLE_CHOICE, "Prompt", listOf(ChoiceOption("a", "A"), ChoiceOption("b", "B")), emptyList(), 1,
        AnswerKey(correct = listOf("b")), "SECRET EXPLANATION", Evidence(1000, 2000), 1,
    )

    private fun seed() {
        repository.savePassage(passage("live", "published"))
        repository.saveQuestion(question("q-live", "live"))
        repository.saveTest(StoredTest("t-live", "ielts_academic", "Live", "mini", 600, null, listOf(StoredPart("live", "Part 1")), "published"))
        repository.savePassage(passage("hidden", "draft"))
        repository.saveQuestion(question("q-hidden", "hidden"))
        repository.saveTest(StoredTest("t-hidden", "ielts_academic", "Hidden", "mini", null, null, listOf(StoredPart("hidden", "Part 1")), "draft"))
    }

    @Test
    fun aTestIsGroupedUnderTheTaskTypeMostOfItsRecordingsHave() {
        fun withType(id: String, type: String) = passage(id, "published").let {
            StoredPassage(it.id, type, it.title, it.accent, it.cefrLevel, it.topics, it.transcript, it.audioKey, it.durationMs, it.status)
        }
        repository.savePassage(withType("talk", "listen_comprehension"))
        repository.savePassage(withType("reply-1", "choose_response"))
        repository.savePassage(withType("reply-2", "choose_response"))
        repository.saveTest(StoredTest("t-mixed", "toeic_lr", "Mixed", "mini", null, null, listOf("talk", "reply-1", "reply-2").map { StoredPart(it, "Part") }, "published"))
        repository.saveTest(StoredTest("t-tie", "toeic_lr", "Tie", "mini", null, null, listOf("talk", "reply-1").map { StoredPart(it, "Part") }, "published"))
        val byId = service.tests(emptyList()).tests.associate { it.id to it.taskType }
        assertEquals("choose_response", byId["t-mixed"])
        assertEquals("listen_comprehension", byId["t-tie"], "a tie goes to the type that comes first")
        assertEquals("choose_response", service.test("t-mixed").summary.taskType)
        repository.savePassage(withType("photo", "toeic_photographs"))
        repository.saveTest(StoredTest("t-photo", "toeic_lr", "Photo", "mini", null, null, listOf(StoredPart("photo", "Part")), "published"))
        assertEquals("photo_description", service.tests(emptyList()).tests.single { it.id == "t-photo" }.taskType, "an exam's own name joins the shared type")
    }

    @Test
    fun onlyPublishedTestsAreListedAndBlankExamCodesAreIgnored() {
        seed()
        assertEquals(listOf("t-live"), service.tests(listOf("", " ")).tests.map { it.id })
        assertTrue(service.tests(listOf("toeic_lr")).tests.isEmpty())
    }

    @Test
    fun aLearnerSeesNeitherTheKeyNorTheExplanationNorTheTranscriptBeforeAnswering() {
        seed()
        val text = Json.encodeToString(service.test("t-live"))
        assertTrue("SECRET" !in text && "\"correct\"" !in text, text)
        assertEquals("https://cdn.example.com/listening/audio/live.mp3", service.test("t-live").parts.single().audioUrl)
        assertFailsWith<NotFound> { service.test("t-hidden") }
    }

    @Test
    fun theKeyOfAQuestionThatIsNotLiveIsNotGivenOut() {
        seed()
        assertFailsWith<NotFound> { service.check("q-hidden", listOf("b")) }
        assertEquals(listOf("b"), service.check("q-live", listOf("a")).key.correct)
    }

    @Test
    fun answersAreBoundedAndSubmissionsAreChecked() {
        seed()
        assertFailsWith<InvalidInput> { service.check("q-live", List(41) { "a" }) }
        assertFailsWith<InvalidInput> { service.check("q-live", listOf("x".repeat(501))) }
        fun submit(mode: String = "practice", answers: List<AnswerSubmission>) =
            service.submit("learner-1", "t-live", SubmitRequest(mode, answers))
        assertFailsWith<InvalidInput> { submit(mode = "speedrun", answers = emptyList()) }
        assertFailsWith<InvalidInput> { submit(answers = listOf(AnswerSubmission("q-live", listOf("a")), AnswerSubmission("q-live", listOf("b")))) }
        assertFailsWith<InvalidInput> { submit(answers = listOf(AnswerSubmission("q-hidden", listOf("b")))) }
    }

    @Test
    fun aSubmissionIsScoredOnTheServerAndStored() {
        seed()
        val right = service.submit("learner-1", "t-live", SubmitRequest("exam", listOf(AnswerSubmission("q-live", listOf("b"))), replaysUsed = -5, durationSec = 99_999_999))
        assertEquals(100, right.percent)
        val wrong = service.submit("learner-1", "t-live", SubmitRequest("practice", listOf(AnswerSubmission("q-live", listOf("a")))))
        assertEquals(0, wrong.percent)
        val unanswered = service.submit("learner-1", "t-live", SubmitRequest("practice", emptyList()))
        assertEquals(0, unanswered.percent, "a question left out counts as unanswered")
        assertEquals(3, setOf(right.attemptId, wrong.attemptId, unanswered.attemptId).size)
    }
}
