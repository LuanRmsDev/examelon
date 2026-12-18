
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.domain.listening.StoredPart
import app.examelon.server.domain.listening.StoredPassage
import app.examelon.server.domain.listening.StoredQuestion
import app.examelon.server.domain.listening.StoredTest
import app.examelon.server.platform.RateLimiter
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.AnswerSubmission
import app.examelon.shared.api.CheckRequest
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.ListeningTestList
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.SubmitRequest
import app.examelon.shared.api.TranscriptSegment
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val ISSUER = "https://test-project.supabase.co/auth/v1"
private const val KID = "test-key"

class ListeningTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(
            mapOf(
                "kid" to KID, "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256",
                "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY),
            ),
        )
    }
    private val json = Json

    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)
        .also { Database.migrate(it) }
    private val repository = JdbcListeningRepository(db)

    /** Part 1: a one-answer question, a multiple-answer one and a gap fill. Part 2: a dictation. */
    private fun seed(status: String = "published") {
        repository.savePassage(passage("p1", "Two colleagues book a room"))
        repository.savePassage(passage("p2", "A short sentence"))
        repository.saveQuestion(
            question("q1", "p1", 1, ListeningEngine.MULTIPLE_CHOICE, AnswerKey(correct = listOf("b")),
                options = listOf(ChoiceOption("a", "Monday"), ChoiceOption("b", "Tuesday"), ChoiceOption("c", "Friday"))),
        )
        repository.saveQuestion(
            question("q2", "p1", 2, ListeningEngine.MULTIPLE_CHOICE, AnswerKey(correct = listOf("a", "c")), selectCount = 2,
                options = listOf(ChoiceOption("a", "Projector"), ChoiceOption("b", "Piano"), ChoiceOption("c", "Whiteboard"))),
        )
        repository.saveQuestion(question("q3", "p1", 3, ListeningEngine.FILL_BLANKS, AnswerKey(slots = listOf(listOf("room 6", "room six"), listOf("Smith")))))
        repository.saveQuestion(question("q4", "p2", 1, ListeningEngine.DICTATION, AnswerKey(slots = listOf(listOf("The meeting starts at nine")))))
        repository.saveTest(
            StoredTest(
                "t1", "ielts_academic", "IELTS mini test", "mini", 600, "2026-11",
                listOf(StoredPart("p1", "Part 1", "Listen and answer."), StoredPart("p2", "Part 2", replayLimit = 1)), status,
            ),
        )
    }

    private fun passage(id: String, title: String) = StoredPassage(
        id, "listen_comprehension", title, "UK", "B2", listOf("work"),
        listOf(TranscriptSegment(0, 4000, "SECRET TRANSCRIPT LINE", "A")), "listening/audio/$id.mp3", 30_000, "published",
    )

    private fun question(
        id: String, passageId: String, order: Int, engine: ListeningEngine, key: AnswerKey,
        options: List<ChoiceOption> = emptyList(), selectCount: Int = 1,
    ) = StoredQuestion(
        id, passageId, order, engine, "Prompt $id", options, emptyList(), selectCount, key,
        "SECRET EXPLANATION $id", Evidence(1000, 2000), 1,
    )

    private fun ApplicationTestBuilder.app(withListening: Boolean = true, recordAttempts: Boolean = false): HttpClient {
        application {
            module(
                SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider),
                listening = repository.takeIf { withListening }, cdnBaseUrl = "https://cdn.example.com/", recordAttempts = recordAttempts,
            )
        }
        return client
    }

    private fun token(subject: String = "learner-1"): String = JWT.create()
        .withKeyId(KID).withIssuer(ISSUER).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    @Test
    fun listsOnlyPublishedTestsAndFiltersByExam() = testApplication {
        seed()
        repository.saveTest(StoredTest("t2", "toeic_lr", "Draft", "mini", null, null, listOf(StoredPart("p1", "x")), "draft"))
        val client = app()
        val all = json.decodeFromString<ListeningTestList>(client.get("/v1/listening/tests") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf("t1"), all.tests.map { it.id })
        assertEquals(4, all.tests.single().questionCount)
        assertTrue(json.decodeFromString<ListeningTestList>(client.get("/v1/listening/tests?exam=toeic_lr") { bearerAuth(token()) }.bodyAsText()).tests.isEmpty())
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/listening/tests/t2") { bearerAuth(token()) }.status, "a draft is not served")
        // Several exam codes at once: IELTS Academic and General Training share a Listening section.
        val either = json.decodeFromString<ListeningTestList>(client.get("/v1/listening/tests?exam=ielts_general&exam=ielts_academic") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf("t1"), either.tests.map { it.id })
    }

    @Test
    fun nothingServedBeforeAnsweringRevealsAKeyAnExplanationOrATranscript() = testApplication {
        seed()
        val client = app()
        for (path in listOf("/v1/listening/tests", "/v1/listening/tests/t1")) {
            val body = client.get(path) { bearerAuth(token()) }.bodyAsText()
            for (secret in listOf("SECRET", "answer_key", "\"key\"", "\"correct\"", "explanation", "evidence", "transcript")) {
                assertFalse(body.contains(secret, ignoreCase = true), "$path leaks $secret")
            }
        }
        val test = json.decodeFromString<ListeningTest>(client.get("/v1/listening/tests/t1") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf("p1", "p2"), test.parts.map { it.passageId })
        assertEquals("https://cdn.example.com/listening/audio/p1.mp3", test.parts[0].audioUrl)
        assertEquals(listOf("q1", "q2", "q3"), test.parts[0].questions.map { it.id })
        assertEquals(1, test.parts[1].replayLimit)
        assertEquals(2, test.parts[0].questions[1].selectCount)
    }

    @Test
    fun theQuestionBankIsNotServedToVisitors() = testApplication {
        seed()
        val client = app()
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/listening/tests").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/listening/tests/t1").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/listening/tests") { header("Authorization", "Bearer nonsense") }.status)
        assertEquals(HttpStatusCode.OK, client.get("/v1/listening/tests") { bearerAuth(token()) }.status)
    }

    @Test
    fun answeringNeedsASignedInLearner() = testApplication {
        seed()
        val client = app()
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/listening/tests/t1/submit").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/listening/questions/q1/check").status)
    }

    @Test
    fun checkingAQuestionReturnsTheReview() = testApplication {
        seed()
        val client = app()
        val wrong = client.post("/v1/listening/questions/q1/check") {
            bearerAuth(token()); contentType(ContentType.Application.Json); setBody(json.encodeToString(CheckRequest(listOf("a"))))
        }
        val review = json.decodeFromString<QuestionReview>(wrong.bodyAsText())
        assertFalse(review.correct)
        assertEquals(listOf("b"), review.key.correct)
        assertEquals("SECRET EXPLANATION q1", review.explanation)
        assertEquals(Evidence(1000, 2000), review.evidence)
        val unknown = client.post("/v1/listening/questions/nope/check") {
            bearerAuth(token()); contentType(ContentType.Application.Json); setBody(json.encodeToString(CheckRequest(listOf("a"))))
        }
        assertEquals(HttpStatusCode.NotFound, unknown.status)
    }

    @Test
    fun aBrokenBodyGetsOurErrorShapeAndNothingAboutTheServer() = testApplication {
        seed()
        val client = app()
        val response = client.post("/v1/listening/questions/q1/check") { bearerAuth(token()); contentType(ContentType.Application.Json); setBody("{not json") }
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals("""{"error":"Invalid request"}""", response.bodyAsText())
    }

    @Test
    fun theKeyOfAQuestionThatIsNotLiveIsNotServed() = testApplication {
        seed()
        // A draft test with its own recording, and a retired recording.
        repository.savePassage(passage("p3", "Draft").let { StoredPassage(it.id, it.taskType, it.title, it.accent, it.cefrLevel, it.topics, it.transcript, it.audioKey, it.durationMs, "draft") })
        repository.saveQuestion(question("q9", "p3", 1, ListeningEngine.MULTIPLE_CHOICE, AnswerKey(correct = listOf("a")), options = listOf(ChoiceOption("a", "A"), ChoiceOption("b", "B"))))
        repository.saveTest(StoredTest("t3", "pte_academic", "Draft", "mini", null, null, listOf(StoredPart("p3", "x")), "draft"))
        val client = app()
        suspend fun check(id: String) = client.post("/v1/listening/questions/$id/check") {
            bearerAuth(token()); contentType(ContentType.Application.Json); setBody(json.encodeToString(CheckRequest(listOf("a"))))
        }
        assertEquals(HttpStatusCode.OK, check("q1").status)
        assertEquals(HttpStatusCode.NotFound, check("q9").status, "a draft's key is not one guess away")
        repository.setTestStatus("t1", "retired")
        assertEquals(HttpStatusCode.NotFound, check("q1").status, "nor is a retired test's")
    }

    @Test
    fun checkingAndSubmittingAreLimitedPerLearner() = testApplication {
        seed()
        application {
            module(
                SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider), listening = repository, cdnBaseUrl = "https://cdn.example.com/",
                limits = RateLimits(checks = RateLimiter(2, java.time.Duration.ofMinutes(1)), submits = RateLimiter(1, java.time.Duration.ofHours(1))),
            )
        }
        suspend fun check(user: String) = client.post("/v1/listening/questions/q1/check") {
            bearerAuth(token(user)); contentType(ContentType.Application.Json); setBody(json.encodeToString(CheckRequest(listOf("a"))))
        }.status
        suspend fun submit(user: String) = client.post("/v1/listening/tests/t1/submit") {
            bearerAuth(token(user)); contentType(ContentType.Application.Json); setBody(json.encodeToString(SubmitRequest("practice", emptyList())))
        }.status
        assertEquals(HttpStatusCode.OK, check("a")); assertEquals(HttpStatusCode.OK, check("a"))
        assertEquals(HttpStatusCode.TooManyRequests, check("a"))
        assertEquals(HttpStatusCode.OK, check("b"))
        assertEquals(HttpStatusCode.OK, submit("a"))
        assertEquals(HttpStatusCode.TooManyRequests, submit("a"))
        assertEquals(HttpStatusCode.OK, submit("b"))
    }

    @Test
    fun byDefaultTheAttemptIsScoredButNothingIsStored() = testApplication {
        seed()
        val client = app()
        val request = SubmitRequest("exam", answers = listOf(AnswerSubmission("q1", listOf("b"))))
        val response = client.post("/v1/listening/tests/t1/submit") {
            bearerAuth(token()); contentType(ContentType.Application.Json); setBody(json.encodeToString(request))
        }
        assertEquals(HttpStatusCode.OK, response.status)
        db.connection.use { conn ->
            conn.createStatement().use { st ->
                for (table in listOf("listening_attempts", "listening_answers")) {
                    st.executeQuery("SELECT COUNT(*) FROM $table").use { rs -> assertTrue(rs.next()); assertEquals(0, rs.getInt(1), "$table stays empty") }
                }
            }
        }
    }

    @Test
    fun submittingScoresOnTheServerSavesTheAttemptAndRevealsTranscripts() = testApplication {
        seed()
        val client = app(recordAttempts = true)
        val request = SubmitRequest(
            mode = "exam", replaysUsed = 1, durationSec = 300,
            answers = listOf(
                AnswerSubmission("q1", listOf("b")),
                AnswerSubmission("q2", listOf("a", "b")), // one right, one wrong: no credit
                AnswerSubmission("q3", listOf("Room 6", "smith")),
                AnswerSubmission("q4", listOf("the meeting starts at nine")),
            ),
        )
        val response = client.post("/v1/listening/tests/t1/submit") {
            bearerAuth(token()); contentType(ContentType.Application.Json); setBody(json.encodeToString(request))
        }
        assertEquals(HttpStatusCode.OK, response.status)
        val result = json.decodeFromString<ListeningResult>(response.bodyAsText())
        assertEquals(3.0, result.earned, 1e-9)
        assertEquals(4.0, result.max)
        assertEquals(75, result.percent)
        assertEquals(listOf("q1", "q2", "q3", "q4"), result.questions.map { it.questionId })
        assertEquals(listOf(true, false, true, true), result.questions.map { it.correct })
        assertEquals(listOf("p1", "p2"), result.passages.map { it.passageId })
        assertEquals("SECRET TRANSCRIPT LINE", result.passages[0].transcript.single().text)

        db.connection.use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery("SELECT user_id, mode, earned, max_score, replays_used, duration_sec FROM listening_attempts WHERE id = '${result.attemptId}'").use { rs ->
                    assertTrue(rs.next())
                    assertEquals(listOf("learner-1", "exam", "3.0", "4.0", "1", "300"), (1..6).map { rs.getString(it) })
                }
                st.executeQuery("SELECT COUNT(*) FROM listening_answers WHERE attempt_id = '${result.attemptId}'").use { rs ->
                    assertTrue(rs.next()); assertEquals(4, rs.getInt(1))
                }
            }
        }
    }

    @Test
    fun unansweredQuestionsScoreZero() = testApplication {
        seed()
        val client = app()
        val response = client.post("/v1/listening/tests/t1/submit") {
            bearerAuth(token()); contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SubmitRequest("practice", emptyList())))
        }
        val result = json.decodeFromString<ListeningResult>(response.bodyAsText())
        assertEquals(0, result.percent)
        assertEquals(4.0, result.max)
    }

    @Test
    fun badSubmissionsAreRefused() = testApplication {
        seed()
        val client = app()
        suspend fun submit(request: SubmitRequest) = client.post("/v1/listening/tests/t1/submit") {
            bearerAuth(token()); contentType(ContentType.Application.Json); setBody(json.encodeToString(request))
        }.status
        assertEquals(HttpStatusCode.BadRequest, submit(SubmitRequest("cheat", emptyList())))
        assertEquals(HttpStatusCode.BadRequest, submit(SubmitRequest("exam", listOf(AnswerSubmission("not-in-this-test", listOf("a"))))))
        assertEquals(HttpStatusCode.BadRequest, submit(SubmitRequest("exam", listOf(AnswerSubmission("q1", listOf("a")), AnswerSubmission("q1", listOf("b"))))))
        assertEquals(HttpStatusCode.BadRequest, submit(SubmitRequest("exam", listOf(AnswerSubmission("q3", listOf("x".repeat(501)))))))
    }

    @Test
    fun withoutADatabaseThereAreNoListeningRoutes() = testApplication {
        val client = app(withListening = false)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/listening/tests") { bearerAuth(token()) }.status)
    }

    @Test
    fun savingAgainUpdatesInsteadOfDuplicating() {
        seed()
        repository.saveQuestion(question("q1", "p1", 1, ListeningEngine.MULTIPLE_CHOICE, AnswerKey(correct = listOf("c"))))
        assertEquals(listOf("c"), assertNotNull(repository.question("q1")).key.correct)
        assertEquals(3, repository.questionsOf(listOf("p1")).size)
    }

    private fun b64(n: BigInteger): String {
        var bytes = n.toByteArray()
        if (bytes.size > 32) bytes = bytes.copyOfRange(bytes.size - 32, bytes.size)
        if (bytes.size < 32) bytes = ByteArray(32 - bytes.size) + bytes
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
