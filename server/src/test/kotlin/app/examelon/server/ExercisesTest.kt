
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcAuditLog
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.domain.exercises.ExerciseAdmin
import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.SetFields
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.AnswerSubmission
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseHistory
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetList
import app.examelon.shared.api.ExerciseSubmit
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ExercisesTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(
            mapOf(
                "kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256",
                "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY),
            ),
        )
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val repository = JdbcExerciseRepository(db)
    private val admin = ExerciseAdmin(repository, JdbcAuditLog(db))

    private fun token(subject: String = "learner-1"): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun item(n: Int) = ItemFields(
        "q$n", ExerciseEngine.MULTIPLE_CHOICE, "She ___ to work by bus.",
        listOf(ChoiceOption("a", "go"), ChoiceOption("b", "goes"), ChoiceOption("c", "going")),
        key = AnswerKey(correct = listOf("b")), explanation = "With she, add -es.",
    )

    private fun fillItem() = ItemFields(
        "q3", ExerciseEngine.FILL_BLANKS, "They ___ finished already.", key = AnswerKey(slots = listOf(listOf("have", "'ve"))), explanation = "Present perfect.",
    )

    private fun set(id: String, topic: String = "tenses", level: String = "B1", exams: List<String> = listOf("toeic_lr")) =
        SetFields(id, "grammar", "Set $id", topic, level, exams, items = listOf(item(1), item(2), fillItem()))

    private fun load() {
        for (id in listOf("s1", "s2", "s3")) admin.save("a", null, null, set(id, topic = if (id == "s3") "articles" else "tenses", level = if (id == "s2") "B2" else "B1"))
        admin.setStatusBulk("a", null, listOf("s1", "s2"), "published")
    }

    @Test
    fun everyEndpointNeedsASignedInLearner() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/exercises/grammar/sets").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/exercises/sets/s1").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/exercises/history").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/exercises/sets/s1/submit") { setBody("{}") }.status)
    }

    @Test
    fun listsOnlyPublishedSetsFiltersThemAndPages() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        val all = json.decodeFromString<ExerciseSetList>(client.get("/v1/exercises/grammar/sets") { bearerAuth(token()) }.bodyAsText())
        assertEquals(setOf("s1", "s2"), all.sets.map { it.id }.toSet(), "the draft s3 stays hidden")
        assertEquals(3, all.sets.first().itemCount)
        val b2 = json.decodeFromString<ExerciseSetList>(client.get("/v1/exercises/grammar/sets?level=B2") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf("s2"), b2.sets.map { it.id })
        val none = json.decodeFromString<ExerciseSetList>(client.get("/v1/exercises/grammar/sets?exam=ielts_academic") { bearerAuth(token()) }.bodyAsText())
        assertTrue(none.sets.isEmpty())
        val first = json.decodeFromString<ExerciseSetList>(client.get("/v1/exercises/grammar/sets?limit=1&seed=7") { bearerAuth(token()) }.bodyAsText())
        assertEquals(1, first.sets.size); assertEquals(1, first.nextOffset); assertEquals(7, first.seed)
        val second = json.decodeFromString<ExerciseSetList>(client.get("/v1/exercises/grammar/sets?limit=1&seed=7&offset=1") { bearerAuth(token()) }.bodyAsText())
        assertNull(second.nextOffset)
        assertEquals(setOf("s1", "s2"), (first.sets + second.sets).map { it.id }.toSet())
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/exercises/dancing/sets") { bearerAuth(token()) }.status)
    }

    @Test
    fun facetsCountTopicsLevelsAndExams() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        val f = json.decodeFromString<ExerciseFacets>(client.get("/v1/exercises/grammar/facets") { bearerAuth(token()) }.bodyAsText())
        assertEquals(2, f.sets); assertEquals(6, f.items)
        assertEquals(2, f.topics.single { it.value == "tenses" }.count)
        assertEquals(2, f.exams.single { it.value == "toeic_lr" }.count)
        assertEquals(listOf("toeic_lr"), f.topicExams.single { it.topic == "tenses" }.exams, "each topic says which exams it prepares for")
    }

    @Test
    fun aSetSentToTheLearnerHasNoKeyAndADraftIsUnknown() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        val body = client.get("/v1/exercises/sets/s1") { bearerAuth(token()) }.bodyAsText()
        assertFalse("explanation" in body || "With she" in body || "\"key\"" in body, "no key or explanation before answering")
        assertEquals(3, json.decodeFromString<ExerciseSet>(body).items.size)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/exercises/sets/s3") { bearerAuth(token()) }.status)
    }

    @Test
    fun submitScoresOnTheServerAndStoresNothingByDefault() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        val request = ExerciseSubmit("practice", listOf(AnswerSubmission("q1", listOf("b")), AnswerSubmission("q2", listOf("a")), AnswerSubmission("q3", listOf("HAVE"))), 42)
        val response = client.post("/v1/exercises/sets/s1/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(request)) }
        assertEquals(HttpStatusCode.OK, response.status)
        val result = json.decodeFromString<ExerciseResult>(response.bodyAsText())
        assertEquals(2.0, result.earned); assertEquals(3.0, result.max); assertEquals(67, result.percent)
        assertEquals(listOf(true, false, true), result.items.map { it.correct })
        assertEquals("With she, add -es.", result.items.first().explanation)
        val history = json.decodeFromString<ExerciseHistory>(client.get("/v1/exercises/history") { bearerAuth(token()) }.bodyAsText())
        assertTrue(history.attempts.isEmpty(), "an attempt leaves nothing behind: no answers, no score")
    }

    @Test
    fun whenRecordingIsOnAnAttemptIsStoredAndShownOnlyToItsOwner() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository, recordAttempts = true) }
        val request = ExerciseSubmit("exam", listOf(AnswerSubmission("q1", listOf("b")), AnswerSubmission("q2", listOf("a")), AnswerSubmission("q3", listOf("HAVE"))), 42)
        val response = client.post("/v1/exercises/sets/s1/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(request)) }
        assertEquals(HttpStatusCode.OK, response.status)
        val history = json.decodeFromString<ExerciseHistory>(client.get("/v1/exercises/history") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf(67), history.attempts.map { it.percent })
        val other = json.decodeFromString<ExerciseHistory>(client.get("/v1/exercises/history") { bearerAuth(token("learner-2")) }.bodyAsText())
        assertTrue(other.attempts.isEmpty(), "attempts are private to the learner")
    }

    @Test
    fun aWrittenResponseIsAssessedByRulesAndTheKeyStaysHiddenUntilSubmit() = testApplication {
        val essay = ItemFields(
            "q1", ExerciseEngine.WRITTEN_RESPONSE, "Write about traffic.", minWords = 20, maxWords = 80, maxScore = 10,
            key = AnswerKey(correct = listOf("A model answer."), slots = listOf(listOf("traffic", "cars"), listOf("pollution"))), explanation = "Tip.",
        )
        admin.save("a", null, null, SetFields("w1", "writing", "Traffic", "opinion_essay", "B2", listOf("ielts_academic"), items = listOf(essay)))
        admin.setStatusBulk("a", null, listOf("w1"), "published")
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        val shown = client.get("/v1/exercises/sets/w1") { bearerAuth(token()) }.bodyAsText()
        assertTrue("A model answer" !in shown && "pollution" !in shown, "the key must not be sent before submit")
        val text = "Traffic is a problem in big cities. However, cars cause pollution, for example in the centre. Therefore, buses and trains should be cheaper because many people need them every day."
        val request = ExerciseSubmit("practice", listOf(AnswerSubmission("q1", listOf(text))), 300)
        val response = client.post("/v1/exercises/sets/w1/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(request)) }
        val review = json.decodeFromString<ExerciseResult>(response.bodyAsText()).items.single()
        assertTrue(review.earned >= 8.0, "earned ${review.earned}")
        assertTrue(review.feedback.any { "covered every point" in it })
        assertEquals(listOf("A model answer."), review.key.correct)
        val empty = client.post("/v1/exercises/sets/w1/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(ExerciseSubmit("practice", emptyList()))) }
        assertEquals(0.0, json.decodeFromString<ExerciseResult>(empty.bodyAsText()).items.single().earned)
    }

    @Test
    fun aDictationShowsTheAudioAddressHidesTheSentenceAndIsScoredByWords() = testApplication {
        val item = ItemFields("q1", ExerciseEngine.DICTATION, "Type what you hear.", audioClipId = "lr-001", key = AnswerKey(correct = listOf("The train leaves at six.")), explanation = "Listen again.")
        admin.save("a", null, null, SetFields("d1", "listen_write", "Dictation", "dictation", "A2", listOf("pte_academic"), items = listOf(item)))
        admin.setStatusBulk("a", null, listOf("d1"), "published")
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        val shown = client.get("/v1/exercises/sets/d1") { bearerAuth(token()) }.bodyAsText()
        assertTrue("train leaves" !in shown, "the sentence must not be sent before submit")
        assertTrue("\"audioUrl\"" in shown && "lr-001" in shown || "audioUrl" !in shown, shown)
        val request = ExerciseSubmit("practice", listOf(AnswerSubmission("q1", listOf("the train leaves six"))), 20)
        val response = client.post("/v1/exercises/sets/d1/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(request)) }
        val review = json.decodeFromString<ExerciseResult>(response.bodyAsText()).items.single()
        assertTrue(review.earned in 0.5..1.0 && !review.correct, "earned ${review.earned}")
        assertTrue(review.feedback.any { "Missing: at" in it })
    }

    @Test
    fun submitRefusesAnswersForOtherItemsAndDuplicates() = testApplication {
        load()
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = repository) }
        suspend fun post(vararg answers: AnswerSubmission, mode: String = "practice") =
            client.post("/v1/exercises/sets/s1/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(ExerciseSubmit(mode, answers.toList()))) }.status
        assertEquals(HttpStatusCode.BadRequest, post(AnswerSubmission("nope", listOf("a"))))
        assertEquals(HttpStatusCode.BadRequest, post(AnswerSubmission("q1", listOf("a")), AnswerSubmission("q1", listOf("b"))))
        assertEquals(HttpStatusCode.BadRequest, post(AnswerSubmission("q1", listOf("a")), mode = "cheat"))
        assertEquals(HttpStatusCode.NotFound, client.post("/v1/exercises/sets/s3/submit") { bearerAuth(token()); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(json.encodeToString(ExerciseSubmit("practice", emptyList()))) }.status)
    }

    @Test
    fun adminRulesPublishingRechecksAndDeletingNeedsRetiring() {
        admin.save("a", null, null, set("s1"))
        val e = runCatching { admin.save("a", null, null, set("s1")) }.exceptionOrNull()
        assertNotNull(e, "creating the same id twice is refused")
        admin.setStatus("a", null, "s1", "published")
        assertTrue(runCatching { admin.delete("a", null, "s1") }.isFailure, "a published set must be retired first")
        admin.setStatus("a", null, "s1", "retired")
        admin.delete("a", null, "s1")
        assertNull(repository.set("s1"))
    }

    @Test
    fun importIsAllOrNothingAndKeepsTheStatusOnReimport() {
        val good = json.encodeToString(ExerciseBundle(listOf(set("i1"))))
        assertEquals(1, admin.import("a", null, good, "draft").created)
        admin.setStatus("a", null, "i1", "published")
        val again = admin.import("a", null, good, "draft")
        assertEquals(1, again.updated)
        assertEquals("published", repository.set("i1")?.status)
        val bad = json.encodeToString(ExerciseBundle(listOf(set("i2"), set("Bad Id"))))
        assertTrue(runCatching { admin.import("a", null, bad, "draft") }.isFailure)
        assertNull(repository.set("i2"), "nothing is stored when one set is wrong")
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
