package app.examelon.server

import app.examelon.server.auth.SupabaseAuthConfig
import app.examelon.server.listenrepeat.ClipCatalog
import app.examelon.server.listenrepeat.Transcriber
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.Rating
import io.ktor.client.request.post
import io.ktor.client.request.setBody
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

    private fun ApplicationTestBuilder.app(transcriber: Transcriber? = null) =
        application { module(SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider), transcriber = transcriber) }

    /** A WAV-shaped body (header only matters to the server; the fake transcriber ignores the samples). */
    private fun fakeWav(size: Int = 32_044) =
        ByteArray(size).also { "RIFF".encodeToByteArray().copyInto(it); "WAVE".encodeToByteArray().copyInto(it, 8) }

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

    @Test
    fun bundledCatalogHas200ShortClipsWithAudio() {
        val catalog = ClipCatalog.fromResources()
        assertEquals(200, catalog.clips.size)
        assertEquals(200, catalog.clips.map { it.id }.toSet().size)
        assertTrue(catalog.clips.all { it.durationMs <= 5000 && it.text.isNotBlank() && catalog.audio(it.id)!!.size > 1000 })
        assertTrue(catalog.clips.map { it.accent }.toSet().size >= 15)
    }

    @Test
    fun clipListHidesTranscriptsAndNeedsNoToken() = testApplication {
        app()
        val body = client.get("/v1/listen-repeat/clips").bodyAsText()
        val list = Json.decodeFromString<ClipListResponse>(body)
        assertEquals(200, list.clips.size)
        assertTrue("text" !in body && "accent" !in body)
    }

    @Test
    fun clipsCanBeFilteredByAccentAndLength() = testApplication {
        app()
        val catalog = ClipCatalog.fromResources()
        val options = Json.decodeFromString<app.examelon.shared.api.FilterOptions>(client.get("/v1/listen-repeat/filters").bodyAsText())
        assertEquals(200, options.accents.sumOf { it.count })
        assertEquals(200, options.lengths.sumOf { it.count })

        suspend fun ids(query: String) =
            Json.decodeFromString<ClipListResponse>(client.get("/v1/listen-repeat/clips$query").bodyAsText()).clips.map { it.id }.toSet()
        val indian = "India / South Asia"
        assertEquals(catalog.clips.filter { it.accent == indian }.map { it.id }.toSet(), ids("?accent=India%20/%20South%20Asia"))
        val two = ids("?accent=$indian&accent=Ireland".replace(" ", "%20"))
        assertEquals(catalog.clips.filter { it.accent == indian || it.accent == "Ireland" }.size, two.size)
        assertEquals(catalog.clips.filter { it.accent == indian && it.length.name == "SHORT" }.map { it.id }.toSet(),
            ids("?accent=India%20/%20South%20Asia&length=short"))
        assertEquals(emptySet(), ids("?accent=Atlantis"))
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/listen-repeat/clips?length=huge").status)
    }

    @Test
    fun audioIsServedAsMp3() = testApplication {
        app()
        val response = client.get("/v1/listen-repeat/clips/lr-001/audio")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("audio/mpeg", response.headers["Content-Type"])
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/listen-repeat/clips/nope/audio").status)
    }

    @Test
    fun attemptNeedsSignIn() = testApplication {
        app(Transcriber { "" })
        assertEquals(HttpStatusCode.Unauthorized, client.post("/v1/listen-repeat/clips/lr-001/attempt") { setBody(fakeWav()) }.status)
    }

    @Test
    fun attemptIsScoredAgainstTheClipText() = testApplication {
        val text = ClipCatalog.fromResources()["lr-001"]!!.text
        app(Transcriber { text })
        val response = client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token()); setBody(fakeWav()) }
        assertEquals(HttpStatusCode.OK, response.status)
        val result = Json.decodeFromString<AttemptResponse>(response.bodyAsText())
        assertEquals(100, result.score)
        assertEquals(Rating.EXCELLENT, result.rating)
        assertEquals(text, result.referenceText)
    }

    @Test
    fun attemptRejectsBadInputAndUnconfiguredServer() = testApplication {
        app(Transcriber { "hello" })
        suspend fun status(clip: String, body: ByteArray) =
            client.post("/v1/listen-repeat/clips/$clip/attempt") { bearerAuth(token()); setBody(body) }.status
        assertEquals(HttpStatusCode.NotFound, status("nope", fakeWav()))
        assertEquals(HttpStatusCode.BadRequest, status("lr-001", ByteArray(5_000)))
        assertEquals(HttpStatusCode.BadRequest, status("lr-001", fakeWav(2_000_000)))
    }

    @Test
    fun attemptWithoutTranscriberIsUnavailable() = testApplication {
        app(null)
        val status = client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token()); setBody(fakeWav()) }.status
        assertEquals(HttpStatusCode.ServiceUnavailable, status)
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.takeLast(32).toByteArray() else it }
        val padded = ByteArray(32 - bytes.size) + bytes
        return Base64.getUrlEncoder().withoutPadding().encodeToString(padded)
    }
}
