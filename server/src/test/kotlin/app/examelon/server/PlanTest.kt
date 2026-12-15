
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.server.platform.RateLimiter
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.PlanResponse
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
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
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import app.examelon.shared.api.PlanLimits
import kotlinx.serialization.json.Json

class PlanTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY)))
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val repository = JdbcPlanRepository(db)
    private val now = Instant.parse("2026-12-12T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private fun sub(user: String, status: String = "active", end: Instant? = null, source: String = "admin", plan: String = "premium") =
        StoredSubscription(user, plan, source, status, end, null, now)

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    @Test
    fun aLearnerWithNoRecordIsOnTheFreePlanWithItsLimits() {
        val plan = PlanService(repository, clock).planOf("nobody")
        assertEquals("free", plan.plan)
        assertNull(plan.source)
        assertEquals(1, plan.limits.testsPerDay)
        assertNull(plan.limits.practicePerDay) // practice is unlimited for free learners
        assertEquals(1, plan.limits.placementTests)
    }

    @Test
    fun theDashboardsLimitsReplaceTheDefaultsAfterTheCacheTime() {
        var at = now
        val moving = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = at
        }
        val service = PlanService(repository, moving, Duration.ofSeconds(15))
        assertEquals(1, service.freeLimits().testsPerDay)
        repository.saveFreeLimits(PlanLimits(testsPerDay = 4, practicePerDay = 20, placementTests = null), "a@x.test")
        assertEquals(1, service.freeLimits().testsPerDay, "read again only after the cache time")
        at = now.plusSeconds(16)
        assertEquals(PlanLimits(4, 20, null), service.freeLimits())
        assertEquals(PlanLimits(4, 20, null), service.planOf("nobody").limits)
        repository.saveFreeLimits(PlanLimits(null, null, null), "a@x.test") // saving again replaces the one row
        at = now.plusSeconds(40)
        assertNull(service.freeLimits().testsPerDay)
    }

    @Test
    fun premiumHasNoLimitsAtAll() {
        repository.save(sub("u1"))
        val plan = PlanService(repository, clock).planOf("u1")
        assertEquals("premium", plan.plan)
        assertEquals("admin", plan.source)
        assertNull(plan.limits.testsPerDay)
        assertNull(plan.limits.practicePerDay)
        assertNull(plan.limits.placementTests)
    }

    @Test
    fun premiumEndsWhenItsPeriodEnds() {
        repository.save(sub("running", end = now.plus(Duration.ofDays(1))))
        repository.save(sub("over", end = now.minusSeconds(1)))
        val service = PlanService(repository, clock)
        assertTrue(service.isPremium("running"))
        assertFalse(service.isPremium("over"))
        assertEquals("free", service.planOf("over").plan)
    }

    @Test
    fun aCanceledPlanKeepsPremiumUntilItsPeriodEndsAndAnExpiredOneNeverDoes() {
        repository.save(sub("canceled", status = "canceled", end = now.plus(Duration.ofDays(3))))
        repository.save(sub("grace", status = "grace", end = now.plus(Duration.ofDays(3))))
        repository.save(sub("expired", status = "expired", end = now.plus(Duration.ofDays(3))))
        val service = PlanService(repository, clock)
        assertTrue(service.isPremium("canceled"))
        assertTrue(service.isPremium("grace"))
        assertFalse(service.isPremium("expired"))
    }

    @Test
    fun savingAgainReplacesTheRecord() {
        repository.save(sub("u1", end = now.plus(Duration.ofDays(1))))
        repository.save(sub("u1", end = null))
        assertEquals(1, repository.count())
        assertNull(repository.subscription("u1")!!.currentPeriodEnd)
        assertTrue(repository.delete("u1"))
        assertFalse(repository.delete("u1"))
    }

    @Test
    fun theDatabaseRefusesAPlanItDoesNotKnow() {
        val failure = runCatching { repository.save(sub("u1", plan = "platinum")) }
        assertTrue(failure.isFailure)
        assertEquals(0, repository.count())
    }

    @Test
    fun theEndpointNeedsASignedInLearner() = testApplication {
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), plans = repository) }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me/plan").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me/plan") { header(HttpHeaders.Authorization, "Bearer nonsense") }.status)
    }

    @Test
    fun eachLearnerSeesOnlyTheirOwnPlanAndItIsNeverCached() = testApplication {
        repository.save(sub("learner-paid"))
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), plans = repository) }
        val paid = client.get("/v1/me/plan") { bearerAuth(token("learner-paid")) }
        assertEquals(HttpStatusCode.OK, paid.status)
        assertEquals("private, no-store", paid.headers["Cache-Control"])
        assertEquals("premium", json.decodeFromString<PlanResponse>(paid.bodyAsText()).plan)
        val free = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token("learner-free")) }.bodyAsText())
        assertEquals("free", free.plan)
        assertEquals(1, free.limits.testsPerDay)
    }

    @Test
    fun withoutADatabaseEveryoneIsOnTheFreePlan() = testApplication {
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider)) }
        val plan = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token("anyone")) }.bodyAsText())
        assertEquals("free", plan.plan)
    }

    @Test
    fun theEndpointIsRateLimited() = testApplication {
        val limits = RateLimits(checks = RateLimiter(1, Duration.ofMinutes(1)))
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), plans = repository, limits = limits) }
        assertEquals(HttpStatusCode.OK, client.get("/v1/me/plan") { bearerAuth(token("u")) }.status)
        assertEquals(HttpStatusCode.TooManyRequests, client.get("/v1/me/plan") { bearerAuth(token("u")) }.status)
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
