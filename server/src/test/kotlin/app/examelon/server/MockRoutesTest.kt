package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.data.jdbc.JdbcMockRepository
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.platform.RateLimiter
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockSession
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
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import java.time.Instant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json

/** The mock test endpoints through HTTP: every one needs a sign-in, and marking a choice as it goes is validated and rate limited. */
class MockRoutesTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY)))
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun app(limits: RateLimits = RateLimits(), block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application {
            module(
                SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), exercises = JdbcExerciseRepository(db), plans = JdbcPlanRepository(db),
                results = JdbcResultsRepository(db), mockSessions = JdbcMockRepository(db), mockPartial = true, limits = limits,
            )
        }
        block()
    }

    private suspend fun ApplicationTestBuilder.start(user: String): MockSession =
        json.decodeFromString(client.post("/v1/mock/toefl_ibt/start") { bearerAuth(token(user)) }.bodyAsText())

    private suspend fun ApplicationTestBuilder.check(user: String, id: String, body: String) = client.post("/v1/mock/$id/sections/0/check") {
        bearerAuth(token(user)); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(body)
    }

    @Test
    fun everyEndpointNeedsASignIn() = app {
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/mock/exams").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/mock/toefl_ibt/start").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/mock/x/sections/0/start").status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/mock/x/sections/0/submit") { setBody("{}") }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/mock/x/sections/0/check") { setBody("{}") }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/mock/x/speaking/0") { setBody("x") }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/mock/x/finish").status)
    }

    @Test
    fun aChoiceIsMarkedOnlyInAnOpenSectionOfTheLearnersOwnTest() = app {
        val session = start("alice")
        val body = json.encodeToString(MockCheck.serializer(), MockCheck(0, "q1", listOf("a")))
        val notOpen = check("alice", session.id, body)
        assertEquals(HttpStatusCode.BadRequest, notOpen.status, "the section has not been started")
        assertEquals("""{"error":"This section is not open."}""", notOpen.bodyAsText(), "the body is read, and the service refuses it")
        assertEquals(HttpStatusCode.NotFound, check("bob", session.id, body).status, "someone else's test does not exist for them")
        assertEquals(HttpStatusCode.BadRequest, check("alice", session.id, "{\"part\":").status, "a broken body")
    }

    @Test
    fun markingIsRateLimited() = app(RateLimits(checks = RateLimiter(1, Duration.ofMinutes(1)))) {
        val session = start("alice")
        val body = json.encodeToString(MockCheck.serializer(), MockCheck(0, "q1", listOf("a")))
        check("alice", session.id, body)
        assertEquals(HttpStatusCode.TooManyRequests, check("alice", session.id, body).status)
    }
}
