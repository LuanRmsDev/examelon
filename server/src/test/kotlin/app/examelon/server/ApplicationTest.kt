package app.examelon.server

import app.examelon.server.auth.SupabaseAuthConfig
import app.examelon.shared.api.MeResponse
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ISSUER = "https://test-project.supabase.co/auth/v1"
private const val KID = "test-key"

class ApplicationTest {
    private val keyPair = KeyPairGenerator.getInstance("EC")
        .apply { initialize(ECGenParameterSpec("secp256r1")) }
        .generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey

    /** Serves our test key as if it came from the project's JWKS endpoint (ES256, like Supabase). */
    private val jwkProvider = JwkProvider { kid ->
        require(kid == KID) { "unknown kid $kid" }
        Jwk.fromValues(
            mapOf(
                "kid" to KID, "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256",
                "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY),
            ),
        )
    }

    private fun ApplicationTestBuilder.app() =
        application { module(SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider)) }

    private fun token(
        subject: String? = "user-123",
        audience: String = "authenticated",
        issuer: String = ISSUER,
        expiresAt: Instant = Instant.now().plusSeconds(3600),
        key: ECPrivateKey = privateKey,
    ): String = JWT.create()
        .withKeyId(KID)
        .withIssuer(issuer)
        .withAudience(audience)
        .apply { if (subject != null) withSubject(subject) }
        .withClaim("email", "learner@example.com")
        .withExpiresAt(expiresAt)
        .sign(Algorithm.ECDSA256(publicKey, key))

    @Test
    fun healthReturnsOk() = testApplication {
        app()
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains("\"status\":\"ok\""))
    }

    @Test
    fun meReturnsUserForValidToken() = testApplication {
        app()
        val response = client.get("/v1/me") { bearerAuth(token()) }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(MeResponse("user-123", "learner@example.com"), Json.decodeFromString(response.bodyAsText()))
    }

    @Test
    fun meRejectsMissingToken() = testApplication {
        app()
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me").status)
    }

    @Test
    fun meRejectsInvalidTokens() = testApplication {
        app()
        val otherKey = KeyPairGenerator.getInstance("EC")
            .apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair().private as ECPrivateKey
        val bad = mapOf(
            "expired" to token(expiresAt = Instant.now().minusSeconds(60)),
            "wrong audience" to token(audience = "anon"),
            "wrong issuer" to token(issuer = "https://evil.supabase.co/auth/v1"),
            "wrong signature" to token(key = otherKey),
            "no subject" to token(subject = null),
            "garbage" to "not-a-jwt",
        )
        for ((case, jwt) in bad) {
            val status = client.get("/v1/me") { bearerAuth(jwt) }.status
            assertEquals(HttpStatusCode.Unauthorized, status, case)
        }
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.takeLast(32).toByteArray() else it }
        val padded = ByteArray(32 - bytes.size) + bytes
        return Base64.getUrlEncoder().withoutPadding().encodeToString(padded)
    }
}
