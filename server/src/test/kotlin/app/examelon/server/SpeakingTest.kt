
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcSpeakingRepository
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.listenrepeat.TranscriptionException
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.speaking.StoredPrompt
import app.examelon.server.platform.RateLimiter
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingHistory
import app.examelon.shared.api.SpeakingPromptList
import app.examelon.shared.api.SpeakingTask
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.util.Base64
import java.util.concurrent.Semaphore
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class SpeakingTest {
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
    private val repository = JdbcSpeakingRepository(db)

    private val reading = "The new library opens at nine every morning and closes at six in the evening"
    private val rate = 16_000
    private fun quiet(seconds: Double) = ShortArray((seconds * rate).toInt())
    private fun tone(seconds: Double) = ShortArray((seconds * rate).toInt()) { (8000 * sin(2 * PI * 440 * it / rate)).toInt().toShort() }

    /** Four seconds of "speech" with one 1.2 s pause in the middle. */
    private val answer = WavAudio(tone(1.5) + quiet(1.2) + tone(1.5), rate).toWav()

    private fun seed() {
        repository.savePrompt(prompt("read-1", SpeakingTask.READ_ALOUD, reading, "published"))
        repository.savePrompt(prompt("topic-1", SpeakingTask.SPEAK_TOPIC, "Describe a place where you like to spend your free time and explain why.", "published"))
        repository.savePrompt(prompt("topic-draft", SpeakingTask.SPEAK_TOPIC, "SECRET DRAFT PROMPT about a holiday you remember well.", "draft"))
    }

    private fun prompt(id: String, task: SpeakingTask, text: String, status: String) =
        StoredPrompt(id, task, "Title $id", text, "B2", listOf("pte_academic"), if (task == SpeakingTask.SPEAK_TOPIC) 15 else 0, 45, status)

    private fun token(subject: String = "learner-1"): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun ApplicationTestBuilder.app(
        heard: String? = reading.lowercase(),
        limits: RateLimits = RateLimits(),
        transcriber: Transcriber? = heard?.let { text -> Transcriber { text } },
        recordAttempts: Boolean = false,
    ): HttpClient {
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), transcriber = transcriber, speaking = repository, limits = limits, recordAttempts = recordAttempts) }
        return client
    }

    private suspend fun HttpClient.attempt(id: String, wav: ByteArray = answer, who: String = "learner-1"): HttpResponse =
        post("/v1/speaking/prompts/$id/attempt") { bearerAuth(token(who)); setBody(wav) }

    private fun feedback(body: String) = json.decodeFromString<SpeakingFeedback>(body)

    @Test
    fun everyEndpointNeedsASignedInLearner() = testApplication {
        seed()
        val client = app()
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/speaking/prompts").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/speaking/prompts/read-1/attempt") { setBody(answer) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/speaking/attempts").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/speaking/attempts/x").status)
        assertEquals(HttpStatusCode.Unauthorized, client.delete("/v1/speaking/attempts/x").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/speaking/prompts") { header(HttpHeaders.Authorization, "Bearer nonsense") }.status)
    }

    @Test
    fun learnersSeeOnlyPublishedPromptsAndCanFilterByTask() = testApplication {
        seed()
        val client = app()
        val all = json.decodeFromString<SpeakingPromptList>(client.get("/v1/speaking/prompts") { bearerAuth(token()) }.bodyAsText())
        assertEquals(setOf("read-1", "topic-1"), all.prompts.map { it.id }.toSet())
        assertEquals(2, all.total)
        val topics = json.decodeFromString<SpeakingPromptList>(client.get("/v1/speaking/prompts?task=speak_topic") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf("topic-1"), topics.prompts.map { it.id })
        assertFalse(client.get("/v1/speaking/prompts") { bearerAuth(token()) }.bodyAsText().contains("SECRET"))
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/speaking/prompts?task=nonsense") { bearerAuth(token()) }.status)
    }

    @Test
    fun promptsComeInARandomOrderThatTheSeedFixesAndPagesThrough() = testApplication {
        for (i in 1..30) repository.savePrompt(prompt("read-%02d".format(i), SpeakingTask.READ_ALOUD, reading, "published"))
        repository.savePrompt(prompt("read-draft", SpeakingTask.READ_ALOUD, reading, "draft"))
        val client = app()
        suspend fun page(query: String) = json.decodeFromString<SpeakingPromptList>(client.get("/v1/speaking/prompts?task=read_aloud&$query") { bearerAuth(token()) }.bodyAsText())

        val first = page("limit=10&seed=7")
        assertEquals(30, first.total)
        assertEquals(7, first.seed)
        assertEquals(10, first.nextOffset)
        assertEquals(first, page("limit=10&seed=7"), "the same seed gives the same order")
        assertTrue(first.prompts.map { it.id } != first.prompts.map { it.id }.sorted(), "not in id order")
        assertTrue(first.prompts.map { it.id } != page("limit=10&seed=8").prompts.map { it.id }, "another seed, another order")

        val second = page("limit=10&seed=7&offset=10")
        val third = page("limit=10&seed=7&offset=20")
        assertEquals(null, third.nextOffset, "the last batch has no next")
        val everything = (first.prompts + second.prompts + third.prompts).map { it.id }
        assertEquals(30, everything.toSet().size, "no prompt twice, none missed")
        assertFalse("read-draft" in everything)

        val fresh = page("limit=10")
        assertNotEquals(0L, fresh.seed, "without a seed the server starts a new order and tells the app which")
    }

    @Test
    fun readAloudIsScoredAgainstTheTextAndSaved() = testApplication {
        seed()
        val client = app(recordAttempts = true)
        val response = client.attempt("read-1")
        assertEquals(HttpStatusCode.OK, response.status, response.bodyAsText())
        val result = feedback(response.bodyAsText())
        assertEquals(SpeakingTask.READ_ALOUD, result.task)
        assertEquals(100, result.criteria.first { it.key == "accuracy" }.score)
        assertEquals(1, result.stats.pauseCount, "the 1.2 s silence is one pause")
        assertTrue(result.stats.longestPauseMs in 1_000..1_400)
        assertTrue(result.words.isNotEmpty())
        assertTrue(result.limits.isNotEmpty(), "the feedback says what it cannot judge")

        val history = json.decodeFromString<SpeakingHistory>(client.get("/v1/speaking/attempts") { bearerAuth(token()) }.bodyAsText())
        assertEquals(listOf(result.attemptId), history.attempts.map { it.id })
        assertEquals("Title read-1", history.attempts.single().title)
        val again = feedback(client.get("/v1/speaking/attempts/${result.attemptId}") { bearerAuth(token()) }.bodyAsText())
        assertEquals(result, again)
    }

    @Test
    fun byDefaultNothingOfTheAnswerIsStored() = testApplication {
        seed()
        val client = app()
        assertEquals(HttpStatusCode.OK, client.attempt("read-1").status)
        val history = json.decodeFromString<SpeakingHistory>(client.get("/v1/speaking/attempts") { bearerAuth(token()) }.bodyAsText())
        assertTrue(history.attempts.isEmpty(), "no transcript, score or feedback is kept")
    }

    @Test
    fun aTopicAnswerGetsMeasuredCriteria() = testApplication {
        seed()
        val client = app(heard = "I like to spend my free time in the botanical garden near my house because it is quiet and green and I can read there")
        val result = feedback(client.attempt("topic-1").bodyAsText())
        assertEquals(setOf("fluency", "vocabulary", "amount"), result.criteria.map { it.key }.toSet())
        assertEquals(emptyList(), result.words)
    }

    @Test
    fun aLearnerCannotReadOrDeleteSomeoneElsesAttempt() = testApplication {
        seed()
        val client = app(recordAttempts = true)
        val id = feedback(client.attempt("read-1", who = "alice").bodyAsText()).attemptId
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/speaking/attempts/$id") { bearerAuth(token("bob")) }.status)
        assertEquals(HttpStatusCode.NotFound, client.delete("/v1/speaking/attempts/$id") { bearerAuth(token("bob")) }.status)
        assertTrue(json.decodeFromString<SpeakingHistory>(client.get("/v1/speaking/attempts") { bearerAuth(token("bob")) }.bodyAsText()).attempts.isEmpty())
        assertEquals(HttpStatusCode.OK, client.get("/v1/speaking/attempts/$id") { bearerAuth(token("alice")) }.status)
    }

    @Test
    fun aLearnerCanEraseTheirOwnAttempt() = testApplication {
        seed()
        val client = app(recordAttempts = true)
        val id = feedback(client.attempt("read-1").bodyAsText()).attemptId
        assertEquals(HttpStatusCode.NoContent, client.delete("/v1/speaking/attempts/$id") { bearerAuth(token()) }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/speaking/attempts/$id") { bearerAuth(token()) }.status)
        assertEquals(HttpStatusCode.NotFound, client.delete("/v1/speaking/attempts/$id") { bearerAuth(token()) }.status)
    }

    @Test
    fun aDraftOrUnknownPromptCannotBeAnswered() = testApplication {
        seed()
        val client = app()
        assertEquals(HttpStatusCode.NotFound, client.attempt("topic-draft").status)
        assertEquals(HttpStatusCode.NotFound, client.attempt("nope").status)
        assertEquals(HttpStatusCode.NotFound, client.attempt("Bad..ID").status)
    }

    @Test
    fun badRecordingsAreRefusedAndNothingIsStored() = testApplication {
        seed()
        val client = app()
        assertEquals(HttpStatusCode.BadRequest, client.attempt("read-1", wav = ByteArray(5_000) { 7 }).status, "not a WAV")
        assertEquals(HttpStatusCode.BadRequest, client.attempt("read-1", wav = ByteArray(10)).status, "too small")
        assertEquals(HttpStatusCode.BadRequest, client.attempt("read-1", wav = ByteArray(4_100_000)).status, "too large")
        assertEquals(HttpStatusCode.BadRequest, client.attempt("read-1", wav = WavAudio(quiet(3.0), rate).toWav()).status, "silence")
        assertTrue(json.decodeFromString<SpeakingHistory>(client.get("/v1/speaking/attempts") { bearerAuth(token()) }.bodyAsText()).attempts.isEmpty())
    }

    @Test
    fun tooLittleSpeechIsNotScoredOrStored() = testApplication {
        seed()
        val client = app(heard = "um okay")
        val response = client.attempt("topic-1")
        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertTrue(response.bodyAsText().contains("could not hear enough"))
        assertTrue(json.decodeFromString<SpeakingHistory>(client.get("/v1/speaking/attempts") { bearerAuth(token()) }.bodyAsText()).attempts.isEmpty())
    }

    @Test
    fun withoutSpeechRecognitionTheAnswerIsUnavailable() = testApplication {
        seed()
        val client = app(transcriber = null)
        assertEquals(HttpStatusCode.ServiceUnavailable, client.attempt("read-1").status)
    }

    @Test
    fun aBusyServerSaysTryAgainInsteadOfQueueing() = testApplication {
        seed()
        val client = app(limits = RateLimits(scoringSlots = Semaphore(0)))
        val response = client.attempt("read-1")
        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertEquals("5", response.headers[HttpHeaders.RetryAfter])
    }

    @Test
    fun aFailedRecognitionIsABadGatewayAndFreesTheSlot() = testApplication {
        seed()
        val slots = Semaphore(1)
        val client = app(transcriber = Transcriber { throw TranscriptionException("boom") }, limits = RateLimits(scoringSlots = slots))
        assertEquals(HttpStatusCode.BadGateway, client.attempt("read-1").status)
        assertEquals(1, slots.availablePermits())
    }

    @Test
    fun answersAreRateLimitedPerAccount() = testApplication {
        seed()
        val client = app(limits = RateLimits(speakingAttempts = RateLimiter(1, java.time.Duration.ofMinutes(1))))
        assertEquals(HttpStatusCode.OK, client.attempt("read-1").status)
        val second = client.attempt("read-1")
        assertEquals(HttpStatusCode.TooManyRequests, second.status)
        assertNotNull(second.headers[HttpHeaders.RetryAfter])
        assertEquals(HttpStatusCode.OK, client.attempt("read-1", who = "someone-else").status, "the limit is per account")
    }

    @Test
    fun theRecordingItselfIsNotKept() {
        val columns = db.connection.use { c ->
            c.metaData.getColumns(null, null, "SPEAKING_ATTEMPTS", null).use { rs -> buildList { while (rs.next()) add(rs.getString("COLUMN_NAME").lowercase()) } }
        }
        assertTrue(columns.isNotEmpty())
        assertTrue(columns.none { it.contains("audio") || it.contains("wav") || it.contains("recording") }, "columns: $columns")
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }

    private fun keyed(id: String, task: SpeakingTask, text: String, answers: List<String>) =
        StoredPrompt(id, task, "Title $id", text, "B2", listOf("svar"), 0, 30, "published", answers)

    /** One app whose "recognised speech" the test changes between attempts. */
    private fun ApplicationTestBuilder.speaker(heard: () -> String) = app(transcriber = Transcriber { heard() })

    @Test
    fun aShortAnswerIsCheckedAgainstTheKeyAndTheKeyIsNotSentBeforeAnswering() = testApplication {
        repository.savePrompt(keyed("sa-1", SpeakingTask.SHORT_ANSWER, "How many days are there in a week?", listOf("seven", "7")))
        var heard = ""
        val client = speaker { heard }
        val listed = client.get("/v1/speaking/prompts?task=short_answer") { bearerAuth(token()) }.bodyAsText()
        assertTrue("How many days" in listed)
        assertFalse("seven" in listed, "the accepted answers must not be in the list")
        assertFalse("answers" in listed)

        heard = "It is seven."
        val right = feedback(client.attempt("sa-1").bodyAsText())
        assertEquals(true, right.correct)
        assertEquals(100, right.overall)
        assertEquals(listOf("seven", "7"), right.answerKey)
        assertEquals("B2", right.level, "a drill carries the prompt's own level, not an estimate")

        heard = "Maybe eight days."
        val wrong = feedback(client.attempt("sa-1").bodyAsText())
        assertEquals(false, wrong.correct)
        assertEquals(0, wrong.overall)
        assertTrue(wrong.limits.any { "accepted answers" in it })
    }

    @Test
    fun anOppositeIsAnAnswerKeyTaskToo() = testApplication {
        repository.savePrompt(keyed("op-1", SpeakingTask.OPPOSITE, "hot", listOf("cold", "cool")))
        var heard = "cold"
        val client = speaker { heard }
        assertEquals(true, feedback(client.attempt("op-1").bodyAsText()).correct)
        heard = "hot"
        assertEquals(false, feedback(client.attempt("op-1").bodyAsText()).correct)
    }

    @Test
    fun aBuiltSentenceIsScoredLikeReadingTheModelSentence() = testApplication {
        val model = "She goes to work by bus every day"
        repository.savePrompt(keyed("sb-1", SpeakingTask.SENTENCE_BUILD, "to work / every day / she goes / by bus", listOf(model)))
        val client = speaker { model }
        val listed = client.get("/v1/speaking/prompts?task=sentence_build") { bearerAuth(token()) }.bodyAsText()
        assertFalse(model in listed, "the model sentence is the answer key")
        val result = feedback(client.attempt("sb-1").bodyAsText())
        assertTrue(result.overall >= 70, "was ${result.overall}")
        assertEquals(listOf(model), result.answerKey)
        assertTrue(result.words.isNotEmpty())
    }

    @Test
    fun aRetellIsScoredByKeyIdeasAndNamesTheMissedOnes() = testApplication {
        val ideas = listOf("The market is on Saturday :: saturday", "It sells fresh bread :: bread|bakery", "It closes at noon :: noon|twelve")
        repository.savePrompt(keyed("rt-1", SpeakingTask.RETELL, "The market is open every Saturday morning. It sells fresh bread and vegetables and it closes at noon.", ideas))
        val client = speaker { "There is a market on Saturday where people go every week" }
        val result = feedback(client.attempt("rt-1").bodyAsText())
        assertEquals(33, result.criteria.first { it.key == "content" }.score)
        assertEquals(listOf("It sells fresh bread", "It closes at noon"), result.answerKey)
    }

    @Test
    fun interviewCueCardAndSituationAreScoredLikeATopic() = testApplication {
        val tasks = listOf(SpeakingTask.INTERVIEW to "iv-1", SpeakingTask.CUE_CARD to "cc-1", SpeakingTask.SITUATION to "st-1")
        tasks.forEach { (task, id) -> repository.savePrompt(keyed(id, task, "Tell me about the town where you grew up and what you liked about it.", emptyList())) }
        val client = speaker { "I grew up in a small town near the sea and I liked the quiet streets and friendly people" }
        tasks.forEach { (task, id) ->
            val result = feedback(client.attempt(id).bodyAsText())
            assertEquals(setOf("fluency", "vocabulary", "amount"), result.criteria.map { it.key }.toSet(), "for $task")
            assertEquals(null, result.correct)
            assertTrue(result.answerKey.isEmpty())
        }
    }
}
