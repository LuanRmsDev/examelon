
package app.examelon.server

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.LimitReached
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcAuditLog
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcUsageRepository
import app.examelon.server.domain.exercises.ExerciseAdmin
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.SetFields
import app.examelon.server.domain.limits.InMemoryUsageRepository
import app.examelon.server.domain.limits.Metrics
import app.examelon.server.domain.limits.UsageRepository
import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.limits.practice
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.LimitReachedError
import app.examelon.shared.api.PlanResponse
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class UsageTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY)))
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val plans = JdbcPlanRepository(db)
    private val usageRepository = JdbcUsageRepository(db)
    private val exercises = JdbcExerciseRepository(db)

    private val noon = Instant.parse("2026-12-12T12:00:00Z")
    private var clock: Clock = Clock.fixed(noon, ZoneOffset.UTC)
    private val movable = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = clock.instant()
    }
    private fun service(repo: UsageRepository = usageRepository) = UsageService(PlanService(plans, movable), repo, movable)

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun premium(user: String) = plans.save(StoredSubscription(user, "premium", "admin", "active", null, null, noon))

    @Test
    fun aFreeLearnerGetsThirtyPracticeStartsAndThenIsRefused() {
        val usage = service()
        repeat(30) { usage.consume("u1", Metrics.PRACTICE) }
        val e = assertFailsWith<LimitReached> { usage.consume("u1", Metrics.PRACTICE) }
        assertEquals(Metrics.PRACTICE, e.metric)
        assertEquals(Instant.parse("2026-12-13T00:00:00Z"), e.resetsAt)
        usage.consume("u2", Metrics.PRACTICE) // another learner is not affected
    }

    @Test
    fun aFreeLearnerGetsOneTestADay() {
        val usage = service()
        usage.consume("u1", Metrics.TEST)
        assertFailsWith<LimitReached> { usage.consume("u1", Metrics.TEST) }
        usage.consume("u1", Metrics.PRACTICE) // practice has its own counter
    }

    @Test
    fun everythingComesBackAtMidnightUtc() {
        val usage = service()
        clock = Clock.fixed(Instant.parse("2026-12-12T23:59:59Z"), ZoneOffset.UTC)
        usage.consume("u1", Metrics.TEST)
        assertFailsWith<LimitReached> { usage.consume("u1", Metrics.TEST) }
        clock = Clock.fixed(Instant.parse("2026-12-13T00:00:00Z"), ZoneOffset.UTC)
        usage.consume("u1", Metrics.TEST)
    }

    @Test
    fun premiumIsNeverCountedOrLimited() {
        premium("vip")
        val usage = service()
        repeat(100) { usage.consume("vip", Metrics.PRACTICE); usage.consume("vip", Metrics.TEST) }
        assertTrue(usageRepository.counts("vip", LocalDate.of(2026, 12, 12)).isEmpty())
        assertNull(usage.usageOf("vip"))
    }

    @Test
    fun theSameStartAgainSoonCountsOnce() {
        val usage = service()
        repeat(5) { usage.consume("u1", Metrics.PRACTICE, "set:s1") }
        assertEquals(1, usage.usageOf("u1")!!.practiceToday)
        clock = Clock.fixed(noon.plusSeconds(16 * 60), ZoneOffset.UTC)
        usage.consume("u1", Metrics.PRACTICE, "set:s1")
        assertEquals(2, usage.usageOf("u1")!!.practiceToday)
    }

    @Test
    fun aStartThatFailsBeforeDoingWorkIsGivenBack() = runBlocking {
        val usage = service()
        assertFailsWith<InvalidInput> { usage.practice("u1") { throw InvalidInput("not a wav") } }
        assertEquals(0, usage.usageOf("u1")!!.practiceToday)
        usage.practice("u1") { "scored" }
        assertEquals(1, usage.usageOf("u1")!!.practiceToday)
    }

    @Test
    fun aCounterNeverGoesBelowZeroAndOldDaysArePurged() {
        usageRepository.refund("u1", Metrics.PRACTICE, LocalDate.of(2026, 12, 12))
        assertTrue(usageRepository.counts("u1", LocalDate.of(2026, 12, 12)).isEmpty())
        usageRepository.tryConsume("u1", Metrics.PRACTICE, LocalDate.of(2026, 12, 1), 5)
        usageRepository.purgeBefore(LocalDate.of(2026, 12, 5))
        assertTrue(usageRepository.counts("u1", LocalDate.of(2026, 12, 1)).isEmpty())
    }

    @Test
    fun theDatabaseRefusesAnUnknownMetricOrANegativeCount() {
        db.connection.use { c ->
            assertFailsWith<java.sql.SQLException> { c.createStatement().execute("INSERT INTO usage_counters VALUES ('u','clicks','2026-12-12',1)") }
            assertFailsWith<java.sql.SQLException> { c.createStatement().execute("INSERT INTO usage_counters VALUES ('u','practice_started','2026-12-12',-1)") }
        }
    }

    @Test
    fun parallelStartsCannotTakeMoreThanTheLimit() {
        for (repo in listOf(usageRepository, InMemoryUsageRepository())) {
            val pool = Executors.newFixedThreadPool(16)
            val won = java.util.concurrent.atomic.AtomicInteger()
            val day = LocalDate.of(2026, 12, 12)
            repeat(60) { pool.submit { if (repo.tryConsume("racer", Metrics.PRACTICE, day, 30) != null) won.incrementAndGet() } }
            pool.shutdown(); assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
            assertEquals(30, won.get(), repo::class.simpleName)
            assertEquals(30, repo.counts("racer", day)[Metrics.PRACTICE])
        }
    }

    // ---- through HTTP ----

    private fun exerciseSet() {
        val items = (1..2).map { n ->
            ItemFields("q$n", ExerciseEngine.MULTIPLE_CHOICE, "She ___ to work.", listOf(ChoiceOption("a", "go"), ChoiceOption("b", "goes")), key = AnswerKey(correct = listOf("b")), explanation = "-es")
        }
        val admin = ExerciseAdmin(exercises, JdbcAuditLog(db))
        for (id in listOf("s1", "s2")) admin.save("a", null, null, SetFields(id, "grammar", "Set $id", "tenses", "B1", listOf("toeic_lr"), items = items))
        admin.setStatusBulk("a", null, listOf("s1", "s2"), "published")
    }

    @Test
    fun openingASetCountsAndThe31stDifferentSetIsAnswered429WithTheResetTime() = testApplication {
        // 30 distinct "sets" cannot be built cheaply, so the counter is filled first and the route is the 31st start.
        exerciseSet()
        repeat(30) { usageRepository.tryConsume("learner", Metrics.PRACTICE, LocalDate.now(ZoneOffset.UTC), 30) }
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = exercises, plans = plans, usage = usageRepository) }
        val refused = client.get("/v1/exercises/sets/s1") { bearerAuth(token("learner")) }
        assertEquals(HttpStatusCode.TooManyRequests, refused.status)
        assertNotNull(refused.headers[HttpHeaders.RetryAfter])
        val body = json.decodeFromString<LimitReachedError>(refused.bodyAsText())
        assertEquals("limit_reached", body.code)
        assertEquals(Metrics.PRACTICE, body.metric)
        assertTrue(body.resetsAt.endsWith("T00:00:00Z"), body.resetsAt)
        // a wrong id costs nothing and other learners are unaffected
        assertEquals(HttpStatusCode.OK, client.get("/v1/exercises/sets/s1") { bearerAuth(token("other")) }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/exercises/sets/nope") { bearerAuth(token("other")) }.status)
        assertEquals(1, usageRepository.counts("other", LocalDate.now(ZoneOffset.UTC))[Metrics.PRACTICE])
    }

    @Test
    fun theSameSetOpenedAgainDoesNotUseAnotherSlotAndPremiumSeesNoUsage() = testApplication {
        exerciseSet()
        premium("vip")
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = exercises, plans = plans, usage = usageRepository) }
        repeat(3) { assertEquals(HttpStatusCode.OK, client.get("/v1/exercises/sets/s1") { bearerAuth(token("free")) }.status) }
        val free = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token("free")) }.bodyAsText())
        assertEquals(1, free.usage!!.practiceToday)
        assertEquals(0, free.usage!!.testsToday)
        val vip = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token("vip")) }.bodyAsText())
        assertNull(vip.usage)
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
