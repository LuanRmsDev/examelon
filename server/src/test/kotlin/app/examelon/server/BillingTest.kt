
package app.examelon.server

import app.examelon.server.core.InvalidInput
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcBillingEventStore
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.domain.billing.BillingOutcome
import app.examelon.server.domain.billing.BillingService
import app.examelon.server.domain.billing.InMemoryBillingEventStore
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.server.feature.billing.BillingConfig
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.PlanResponse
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
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class BillingTest {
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
    private val events = JdbcBillingEventStore(db)
    private val now = Instant.parse("2026-12-12T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val service = BillingService(plans, events, clock = clock)
    private val secret = "a-long-shared-secret-for-tests-1234"
    private val user = "3f2b8c1e-0000-4000-8000-0000000000a1"

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun event(
        type: String, id: String, at: Long = now.toEpochMilli(), user: String = this.user, entitlements: String = "\"premium\"",
        end: Long? = now.plusSeconds(30L * 86400).toEpochMilli(), store: String = "PLAY_STORE",
    ) = """{"api_version":"1.0","event":{"type":"$type","id":"$id","app_user_id":"$user","entitlement_ids":[$entitlements],"event_timestamp_ms":$at,""" +
        (end?.let { "\"expiration_at_ms\":$it," } ?: "") + """"store":"$store"}}"""

    @Test
    fun aPurchaseMakesTheLearnerPremiumUntilThePeriodEnds() {
        assertEquals(BillingOutcome.APPLIED, service.handle(event("INITIAL_PURCHASE", "e1")))
        val plan = PlanService(plans, clock).planOf(user)
        assertEquals("premium", plan.plan)
        assertEquals("store", plan.source)
        assertEquals(now.plusSeconds(30L * 86400).toString(), plan.renewsAt)
        // after the period it is over, even if no expiry event ever arrived
        assertEquals("free", PlanService(plans, Clock.fixed(now.plusSeconds(31L * 86400), ZoneOffset.UTC)).planOf(user).plan)
    }

    @Test
    fun theSameEventTwiceIsAppliedOnce() {
        assertEquals(BillingOutcome.APPLIED, service.handle(event("INITIAL_PURCHASE", "e1")))
        assertEquals(BillingOutcome.DUPLICATE, service.handle(event("INITIAL_PURCHASE", "e1")))
    }

    @Test
    fun cancelingKeepsPremiumUntilTheEndAndExpiryEndsIt() {
        service.handle(event("INITIAL_PURCHASE", "e1", at = now.toEpochMilli()))
        service.handle(event("CANCELLATION", "e2", at = now.toEpochMilli() + 1000))
        assertEquals("canceled", plans.subscription(user)!!.status)
        assertEquals("premium", PlanService(plans, clock).planOf(user).plan)
        service.handle(event("EXPIRATION", "e3", at = now.toEpochMilli() + 2000, end = now.toEpochMilli() + 1000))
        assertEquals("expired", plans.subscription(user)!!.status)
        assertEquals("free", PlanService(plans, clock).planOf(user).plan)
    }

    @Test
    fun aBillingProblemKeepsPremiumForAGracePeriod() {
        service.handle(event("BILLING_ISSUE", "e1"))
        assertEquals("grace", plans.subscription(user)!!.status)
        assertEquals("premium", PlanService(plans, clock).planOf(user).plan)
    }

    @Test
    fun anOldEventArrivingLateDoesNotUndoANewerOne() {
        service.handle(event("RENEWAL", "e2", at = now.toEpochMilli() + 5000))
        assertEquals(BillingOutcome.IGNORED, service.handle(event("EXPIRATION", "e1", at = now.toEpochMilli(), end = now.toEpochMilli() - 1000)))
        assertEquals("active", plans.subscription(user)!!.status)
    }

    @Test
    fun anExpiryNeverRemovesAGrantMadeByHandButAPurchaseReplacesIt() {
        plans.save(StoredSubscription(user, "premium", "admin", "active", null, "gift", now))
        assertEquals(BillingOutcome.IGNORED, service.handle(event("EXPIRATION", "e1", end = now.toEpochMilli() - 1)))
        assertEquals("admin", plans.subscription(user)!!.source)
        assertEquals(BillingOutcome.APPLIED, service.handle(event("INITIAL_PURCHASE", "e2")))
        assertEquals("store", plans.subscription(user)!!.source)
    }

    @Test
    fun aWebPurchaseIsMarkedStripe() {
        service.handle(event("INITIAL_PURCHASE", "e1", store = "STRIPE"))
        assertEquals("stripe", plans.subscription(user)!!.source)
    }

    @Test
    fun eventsThatMeanNothingHereAreIgnored() {
        assertEquals(BillingOutcome.IGNORED, service.handle(event("TEST", "t1")))
        assertEquals(BillingOutcome.IGNORED, service.handle(event("INITIAL_PURCHASE", "t2", user = "\$RCAnonymousID:abc")))
        assertEquals(BillingOutcome.IGNORED, service.handle(event("INITIAL_PURCHASE", "t3", user = "not-a-uuid")))
        assertEquals(BillingOutcome.IGNORED, service.handle(event("INITIAL_PURCHASE", "t4", entitlements = "\"other\"")))
        assertEquals(BillingOutcome.IGNORED, service.handle(event("INITIAL_PURCHASE", "t5", entitlements = "")))
        assertNull(plans.subscription(user))
    }

    @Test
    fun garbageIsABadRequest() {
        for (body in listOf("", "not json", "[]", "{}", """{"event":{"type":"RENEWAL"}}""", """{"event":{"id":"x"}}""")) {
            assertFailsWith<InvalidInput>(body) { service.handle(body) }
        }
    }

    @Test
    fun aFailedSaveLetsTheProviderRetry() {
        val broken = object : app.examelon.server.domain.plan.PlanRepository by plans {
            override fun save(subscription: StoredSubscription) = error("database down")
        }
        val flaky = BillingService(broken, events, clock = clock)
        assertFailsWith<IllegalStateException> { flaky.handle(event("INITIAL_PURCHASE", "e1")) }
        assertEquals(BillingOutcome.APPLIED, service.handle(event("INITIAL_PURCHASE", "e1")), "the id was given back, so the retry is applied")
    }

    @Test
    fun theStoreRemembersEachIdOnceAndPurgesOldOnes() {
        assertTrue(events.firstTime("x", now))
        assertTrue(!events.firstTime("x", now))
        events.purgeBefore(now.plusSeconds(1))
        assertTrue(events.firstTime("x", now))
        val memory = InMemoryBillingEventStore()
        assertTrue(memory.firstTime("y", now)); assertTrue(!memory.firstTime("y", now))
    }

    // ---- the public route ----

    private fun app(config: BillingConfig? = BillingConfig(secret), block: suspend io.ktor.server.testing.ApplicationTestBuilder.() -> Unit) = testApplication {
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), plans = plans, billing = config, billingEvents = events) }
        block()
    }

    @Test
    fun theWebhookRefusesACallWithoutTheSecret() = app {
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/billing/revenuecat") { setBody(event("INITIAL_PURCHASE", "r1")) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/billing/revenuecat") { header(HttpHeaders.Authorization, "Bearer wrong"); setBody(event("INITIAL_PURCHASE", "r1")) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/billing/revenuecat") { header(HttpHeaders.Authorization, secret); setBody(event("INITIAL_PURCHASE", "r1")) }.status)
        assertNull(plans.subscription(user))
    }

    @Test
    fun theWebhookAppliesAnEventAndTheLearnerSeesPremium() = app {
        val r = client.post("/v1/billing/revenuecat") { header(HttpHeaders.Authorization, "Bearer $secret"); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(event("INITIAL_PURCHASE", "r1", end = Instant.now().plusSeconds(86400).toEpochMilli(), at = Instant.now().toEpochMilli())) }
        assertEquals(HttpStatusCode.OK, r.status)
        val plan = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token(user)) }.bodyAsText())
        assertEquals("premium", plan.plan)
        assertEquals("store", plan.source)
    }

    @Test
    fun theWebhookAnswersBadRequestForGarbageAndTooLargeForABigBody() = app {
        val bad = client.post("/v1/billing/revenuecat") { header(HttpHeaders.Authorization, "Bearer $secret"); setBody("nope") }
        assertEquals(HttpStatusCode.BadRequest, bad.status)
        val big = client.post("/v1/billing/revenuecat") { header(HttpHeaders.Authorization, "Bearer $secret"); setBody("x".repeat(70 * 1024)) }
        assertEquals(HttpStatusCode.PayloadTooLarge, big.status)
    }

    @Test
    fun withoutASecretTheWebhookDoesNotExist() = app(config = null) {
        assertEquals(HttpStatusCode.NotFound, client.post("/v1/billing/revenuecat") { header(HttpHeaders.Authorization, "Bearer $secret"); setBody(event("INITIAL_PURCHASE", "r1")) }.status)
    }

    @Test
    fun aShortSecretIsRefusedAtStartup() {
        assertFailsWith<IllegalArgumentException> { BillingConfig("short") }
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
