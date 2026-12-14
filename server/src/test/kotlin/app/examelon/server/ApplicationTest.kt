
package app.examelon.server

import app.examelon.server.core.SessionCheck
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcClipRepository
import app.examelon.server.data.jdbc.JdbcSessionCheck
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.Transcriber
import app.examelon.server.domain.storage.asciiSafe
import app.examelon.server.domain.storage.objectMetadata
import app.examelon.server.domain.storage.withAudioKey
import app.examelon.server.platform.RateLimiter
import app.examelon.server.platform.RateLimits
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.MeResponse
import app.examelon.shared.api.Rating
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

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

    private fun ApplicationTestBuilder.app(
        transcriber: Transcriber? = null,
        clips: ClipCatalog = ClipCatalog.fromResources(),
        sessions: SessionCheck? = null,
        limits: RateLimits = RateLimits(),
    ) = application {
        val auth = SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider).also { it.sessionCheck = sessions }
        module(auth, clips = clips, transcriber = transcriber, limits = limits)
    }

    /** The catalog the server builds from the clips table, with the audio on the CDN. */
    private fun cdnCatalog(): ClipCatalog {
        val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)
        Database.migrate(db)
        val repository = JdbcClipRepository(db)
        ClipCatalog.fromResources().clips.forEach {
            repository.save(it.withAudioKey(), ClipCatalog.EXERCISE, "speaking", "en", "CC0-1.0")
        }
        return ClipCatalog.fromRepository(repository, "https://cdn.example.com/")
    }

    /** A WAV-shaped body (header only matters to the server; the fake transcriber ignores the samples). */
    private fun fakeWav(size: Int = 32_044) =
        ByteArray(size).also { "RIFF".encodeToByteArray().copyInto(it); "WAVE".encodeToByteArray().copyInto(it, 8) }

    private fun token(
        subject: String? = "user-123",
        audience: String = "authenticated",
        issuer: String = ISSUER,
        expiresAt: Instant = Instant.now().plusSeconds(3600),
        key: ECPrivateKey = privateKey,
        session: String? = null,
        anonymous: Boolean = false,
    ): String = JWT.create()
        .withKeyId(KID)
        .withIssuer(issuer)
        .withAudience(audience)
        .apply { if (subject != null) withSubject(subject) }
        .withClaim("email", "learner@example.com")
        .apply { if (session != null) withClaim("session_id", session) }
        .apply { if (anonymous) withClaim("is_anonymous", true) }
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
    fun everyAnswerCarriesARequestId() = testApplication {
        app()
        val generated = client.get("/health").headers["X-Request-Id"]
        assertTrue(!generated.isNullOrBlank())
        assertEquals("abc-12345678", client.get("/health") { header("X-Request-Id", "abc-12345678") }.headers["X-Request-Id"])
        // A client-supplied id with odd characters is not trusted: it would end up in the logs.
        val replaced = client.get("/health") { header("X-Request-Id", "bad id\t<x>") }.headers["X-Request-Id"]
        assertTrue(!replaced.isNullOrBlank() && replaced.all { it.isLetterOrDigit() || it == '-' })
    }

    @Test
    fun meReturnsUserForValidToken() = testApplication {
        app()
        val response = client.get("/v1/me") { bearerAuth(token()) }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(MeResponse("user-123", "learner@example.com"), Json.decodeFromString(response.bodyAsText()))
    }

    @Test
    fun aTokenStopsWorkingAsSoonAsItsSessionIsGone() = testApplication {
        val live = mutableSetOf("11111111-1111-1111-1111-111111111111")
        app(sessions = SessionCheck { it in live })
        val jwt = token(session = "11111111-1111-1111-1111-111111111111")
        assertEquals(HttpStatusCode.OK, client.get("/v1/me") { bearerAuth(jwt) }.status)
        live.clear() // the account was deleted, or the learner signed out
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me") { bearerAuth(jwt) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me") { bearerAuth(token()) }.status, "no session_id claim")
    }

    @Test
    fun sessionLookupAgainstTheAuthTable() {
        val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)
        db.connection.use {
            it.createStatement().use { st ->
                st.execute("CREATE SCHEMA auth")
                st.execute("CREATE TABLE auth.sessions (id UUID PRIMARY KEY)")
                st.execute("INSERT INTO auth.sessions VALUES ('11111111-1111-1111-1111-111111111111')")
            }
        }
        val check = JdbcSessionCheck(db)
        assertTrue(check.isActive("11111111-1111-1111-1111-111111111111"))
        assertEquals(false, check.isActive("22222222-2222-2222-2222-222222222222"))
        assertEquals(false, check.isActive("not-a-uuid"))
        db.connection.use { it.createStatement().use { st -> st.execute("DELETE FROM auth.sessions") } }
        assertEquals(false, check.isActive("11111111-1111-1111-1111-111111111111"))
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
    fun migratedAudioCarriesTheMetadataTheAppCategorizesBy() {
        val clip = ClipCatalog.fromResources()["lr-001"]!!
        val meta = clip.objectMetadata()
        assertEquals("listen-repeat/audio/lr-001.mp3", clip.withAudioKey().audioKey)
        assertEquals(
            mapOf("clip-id" to "lr-001", "accent" to "New Zealand", "length" to "medium", "skill" to "speaking", "exercise" to "listen-repeat"),
            meta.filterKeys { it in setOf("clip-id", "accent", "length", "skill", "exercise") },
        )
        assertEquals("CC0-1.0", meta["license"])
        assertTrue(meta.values.all { v -> v.all { it.code in 32..126 } })
        assertEquals("Hello%20caf%C3%A9", asciiSafe("Hello café"))
    }

    @Test
    fun databaseCatalogKeepsTheMetadataItWasGiven() {
        val local = ClipCatalog.fromResources()
        val fromDb = cdnCatalog()
        assertEquals(local.clips.size, fromDb.clips.size)
        val expected = local["lr-001"]!!
        val actual = fromDb["lr-001"]!!
        assertEquals(expected.copy(audioKey = "listen-repeat/audio/lr-001.mp3"), actual)
        assertEquals(expected.length, actual.length)
        assertEquals(local.filterOptions, fromDb.filterOptions)
    }

    @Test
    fun cdnCatalogGivesSummariesAPublicAudioUrl() = testApplication {
        app(clips = cdnCatalog())
        val clip = Json.decodeFromString<ClipListResponse>(client.get("/v1/listen-repeat/clips").bodyAsText()).clips.first()
        assertEquals("https://cdn.example.com/listen-repeat/audio/${clip.id}.mp3", clip.audioUrl)
    }

    @Test
    fun audioEndpointRedirectsToTheCdn() = testApplication {
        app(clips = cdnCatalog())
        val noFollow = createClient { followRedirects = false }
        val response = noFollow.get("/v1/listen-repeat/clips/lr-001/audio")
        assertEquals(HttpStatusCode.Found, response.status)
        assertEquals("https://cdn.example.com/listen-repeat/audio/lr-001.mp3", response.headers["Location"])
    }

    @Test
    fun clipListHidesTranscriptsAndNeedsNoToken() = testApplication {
        app()
        val body = client.get("/v1/listen-repeat/clips").bodyAsText()
        val list = Json.decodeFromString<ClipListResponse>(body)
        // Only a small batch per request, to keep the payload (and the bill) small.
        assertEquals(10, list.clips.size)
        assertEquals(200, list.total)
        assertEquals(10, list.nextOffset)
        assertTrue("\"text\"" !in body && "\"accent\"" !in body)
    }

    @Test
    fun batchesContinueTheSameRandomOrderWithoutRepeats() = testApplication {
        app()
        suspend fun batch(query: String) = Json.decodeFromString<ClipListResponse>(client.get("/v1/listen-repeat/clips$query").bodyAsText())
        val first = batch("")
        val seen = first.clips.map { it.id }.toMutableList()
        var next = first.nextOffset
        while (next != null) {
            val page = batch("?seed=${first.seed}&offset=$next&limit=50")
            assertEquals(first.seed, page.seed)
            seen += page.clips.map { it.id }
            next = page.nextOffset
        }
        assertEquals(200, seen.size)
        assertEquals(200, seen.toSet().size, "every clip exactly once")
        assertEquals(first.clips, batch("?seed=${first.seed}").clips, "the same seed gives the same order")
        assertTrue(batch("").clips != first.clips, "a new session is shuffled differently")
        assertEquals(50, batch("?limit=9999").clips.size, "the batch size is capped")
        assertEquals(1, batch("?limit=0").clips.size)
        assertEquals(emptyList(), batch("?offset=5000").clips)
        assertEquals(null, batch("?offset=5000").nextOffset)
    }

    @Test
    fun clipsCanBeFilteredByAccentAndLength() = testApplication {
        app()
        val catalog = ClipCatalog.fromResources()
        val options = Json.decodeFromString<app.examelon.shared.api.FilterOptions>(client.get("/v1/listen-repeat/filters").bodyAsText())
        assertEquals(200, options.accents.sumOf { it.count })
        assertEquals(200, options.lengths.sumOf { it.count })

        suspend fun ids(query: String): Set<String> {
            val sep = if ("?" in query) "&" else "?"
            val out = mutableSetOf<String>()
            var offset: Int? = 0
            while (offset != null) {
                val page = Json.decodeFromString<ClipListResponse>(client.get("/v1/listen-repeat/clips$query${sep}seed=1&limit=50&offset=$offset").bodyAsText())
                out += page.clips.map { it.id }
                offset = page.nextOffset
            }
            return out
        }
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
    fun anonymousSignInsAreNotLearners() = testApplication {
        app()
        assertEquals(HttpStatusCode.OK, client.get("/v1/me") { bearerAuth(token()) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me") { bearerAuth(token(anonymous = true)) }.status)
    }

    @Test
    fun aLearnerCannotRunSpeechRecognitionWithoutLimit() = testApplication {
        val text = ClipCatalog.fromResources()["lr-001"]!!.text
        app(Transcriber { text }, limits = RateLimits(attempts = RateLimiter(2, java.time.Duration.ofMinutes(1))))
        suspend fun attempt(user: String) =
            client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token(subject = user)); setBody(fakeWav()) }
        assertEquals(HttpStatusCode.OK, attempt("a").status)
        assertEquals(HttpStatusCode.OK, attempt("a").status)
        val over = attempt("a")
        assertEquals(HttpStatusCode.TooManyRequests, over.status)
        assertTrue((over.headers["Retry-After"]?.toLongOrNull() ?: 0) > 0)
        assertEquals(HttpStatusCode.OK, attempt("b").status, "the limit is per account")
    }

    @Test
    fun whenEveryAnalysisSlotIsBusyTheServerSaysSoInsteadOfPilingUp() = testApplication {
        val slots = java.util.concurrent.Semaphore(1).also { it.acquire() } // someone else is being analysed
        app(Transcriber { "hello" }, limits = RateLimits(scoringSlots = slots))
        val busy = client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token()); setBody(fakeWav()) }
        assertEquals(HttpStatusCode.ServiceUnavailable, busy.status)
        slots.release()
        assertEquals(HttpStatusCode.OK, client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token()); setBody(fakeWav()) }.status)
        assertEquals(1, slots.availablePermits(), "the slot is given back after each analysis")
    }

    @Test
    fun attemptWithoutTranscriberIsUnavailable() = testApplication {
        app(null)
        val status = client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token()); setBody(fakeWav()) }.status
        assertEquals(HttpStatusCode.ServiceUnavailable, status)
    }

    @Test
    fun anOversizedRecordingIsRefusedWithoutBeingAnalysed() = testApplication {
        var called = false
        app(Transcriber { called = true; "hello" })
        val status = client.post("/v1/listen-repeat/clips/lr-001/attempt") { bearerAuth(token()); setBody(fakeWav(5_000_000)) }.status
        assertEquals(HttpStatusCode.BadRequest, status)
        assertTrue(!called, "the recording must be refused before the transcriber runs")
    }

    @Test
    fun aDeploymentDoesNotAcceptLocalhostEvenWhenCorsOriginsIsForgotten() = testApplication {
        application {
            val auth = SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider)
            module(auth, selfOrigin = "https://api.example.com", corsOrigins = null)
        }
        assertEquals(HttpStatusCode.Forbidden, client.get("/health") { header(HttpHeaders.Origin, "http://localhost:3000") }.status)
        assertEquals(HttpStatusCode.OK, client.get("/health") { header(HttpHeaders.Origin, "https://api.example.com") }.status)
    }

    @Test
    fun developmentStillAcceptsLocalhost() = testApplication {
        application {
            val auth = SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider)
            module(auth, selfOrigin = null, corsOrigins = null)
        }
        assertEquals(HttpStatusCode.OK, client.get("/health") { header(HttpHeaders.Origin, "http://localhost:3000") }.status)
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.takeLast(32).toByteArray() else it }
        val padded = ByteArray(32 - bytes.size) + bytes
        return Base64.getUrlEncoder().withoutPadding().encodeToString(padded)
    }
}
