
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcAuditLog
import app.examelon.server.data.jdbc.JdbcClipAdminRepository
import app.examelon.server.data.jdbc.JdbcClipRepository
import app.examelon.server.data.jdbc.JdbcListeningRepository
import app.examelon.server.data.jdbc.JdbcSpeakingRepository
import app.examelon.server.domain.admin.CheckDto
import app.examelon.server.domain.admin.Enrollment
import app.examelon.server.domain.admin.GoTrue
import app.examelon.server.domain.admin.GoTrueFactor
import app.examelon.server.domain.admin.GoTrueSession
import app.examelon.server.domain.admin.SystemDto
import app.examelon.server.domain.listening.ListeningAdmin
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatAdmin
import app.examelon.server.domain.speaking.SpeakingAdmin
import app.examelon.server.domain.storage.Mp3
import app.examelon.server.domain.storage.ObjectStore
import app.examelon.server.domain.storage.ObjectUpload
import app.examelon.server.domain.storage.StorageUsage
import app.examelon.server.domain.storage.withAudioKey
import app.examelon.server.feature.admin.AdminConfig
import app.examelon.server.feature.admin.AdminDeps
import app.examelon.server.feature.admin.AdminSessions
import app.examelon.server.feature.admin.AdminTokenVerifier
import app.examelon.server.feature.admin.AttemptLimiter
import app.examelon.server.feature.admin.ImportToken
import app.examelon.server.platform.SupabaseAuthConfig
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

private const val ISSUER = "https://test-project.supabase.co/auth/v1"
private const val CDN = "https://cdn.test"
private const val ADMIN_EMAIL = "boss@example.com"
private const val GOOD_CODE = "123456"

private class FakeStore : ObjectStore {
    val objects = ConcurrentHashMap<String, ObjectUpload>()
    /** When each file was written; a test can make one look older. */
    val written = ConcurrentHashMap<String, java.time.Instant>()
    var failDeletes = false
    override fun put(upload: ObjectUpload) { objects[upload.key] = upload; written[upload.key] = java.time.Instant.now() }
    override fun list(prefix: String) = objects.values.filter { it.key.startsWith(prefix) }
        .map { app.examelon.server.domain.storage.StoredObject(it.key, it.bytes.size.toLong(), written[it.key] ?: java.time.Instant.now()) }
    override fun delete(key: String) { if (failDeletes) error("storage is down"); objects.remove(key) }
    override fun exists(key: String) = objects.containsKey(key)
    override fun usage(prefix: String) = StorageUsage(objects.size.toLong(), objects.values.sumOf { it.bytes.size.toLong() })
    override fun ping() = true
}

/** Supabase Auth, as far as the dashboard sign-in sees it. */
private class FakeGoTrue(private val signer: (sub: String, email: String, aal: String, session: String) -> String) : GoTrue {
    class User(val id: String, val email: String, val password: String, val confirmed: Boolean = true) { val factors = mutableListOf<MutableMap<String, Any>>() }
    val users = mutableMapOf<String, User>()
    private val refreshTokens = mutableMapOf<String, User>()
    val signedOut = mutableListOf<String>()

    fun addUser(email: String, password: String, confirmed: Boolean = true) = User(UUID.randomUUID().toString(), email, password, confirmed).also { users[email] = it }

    private fun byToken(token: String) = users.values.first { it.id == JWT.decode(token).subject }
    private fun session(u: User, aal: String): GoTrueSession {
        val refresh = "refresh-" + UUID.randomUUID()
        refreshTokens[refresh] = u
        return GoTrueSession(signer(u.id, u.email, aal, "sess-" + u.id), refresh, 3600, u.id, u.email, u.confirmed)
    }

    override fun passwordLogin(email: String, password: String) =
        users[email.lowercase()]?.takeIf { it.password == password }?.let { session(it, "aal1") }

    override fun refresh(refreshToken: String) = refreshTokens.remove(refreshToken)?.let { session(it, "aal2") }
    override fun factors(accessToken: String) = byToken(accessToken).factors.map { GoTrueFactor(it["id"] as String, "totp", it["verified"] as Boolean) }
    override fun deleteFactor(accessToken: String, factorId: String) { byToken(accessToken).factors.removeIf { it["id"] == factorId } }
    override fun enrollTotp(accessToken: String): Enrollment {
        val id = UUID.randomUUID().toString()
        byToken(accessToken).factors += mutableMapOf<String, Any>("id" to id, "verified" to false)
        // Like the real API: raw SVG text with a prolog, quotes and # in it, not a data URL.
        return Enrollment(id, """<?xml version="1.0" standalone="no"?><svg xmlns="http://www.w3.org/2000/svg" width="9" height="9"><rect width="9" height="9" fill="#fff"/><rect width="3" height="3" fill="#000"/></svg>""", "JBSWY3DPEHPK3PXP")
    }
    override fun challenge(accessToken: String, factorId: String) = "challenge-$factorId"
    override fun verify(accessToken: String, factorId: String, challengeId: String, code: String): GoTrueSession? {
        if (code != GOOD_CODE) return null
        val u = byToken(accessToken)
        u.factors.first { it["id"] == factorId }["verified"] = true
        return session(u, "aal2")
    }
    override fun signOut(accessToken: String) { signedOut += accessToken }
}

class AdminTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val jwkProvider = JwkProvider { Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY))) }
    private val auth = SupabaseAuthConfig(issuer = ISSUER, jwkProvider = jwkProvider)
    private val json = Json { ignoreUnknownKeys = true }

    private fun sign(sub: String, email: String, aal: String, session: String, expires: Instant = Instant.now().plusSeconds(3600)): String =
        JWT.create().withKeyId("k").withIssuer(ISSUER).withAudience("authenticated").withSubject(sub).withClaim("email", email)
            .withClaim("aal", aal).withClaim("session_id", session)
            .withClaim("amr", if (aal == "aal2") listOf(mapOf("method" to "totp", "timestamp" to 1), mapOf("method" to "password", "timestamp" to 0)) else listOf(mapOf("method" to "password", "timestamp" to 0)))
            .withExpiresAt(expires).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private class World(val gotrue: FakeGoTrue, val store: FakeStore, val catalog: ClipCatalog, val deps: AdminDeps, val clips: JdbcClipAdminRepository, val listening: JdbcListeningRepository, val speaking: JdbcSpeakingRepository, val plans: app.examelon.server.data.jdbc.JdbcPlanRepository, val accounts: FakeAccounts, val profiles: app.examelon.server.data.jdbc.JdbcProfileRepository, val results: app.examelon.server.data.jdbc.JdbcResultsRepository)

    private fun world(clock: Clock = Clock.systemUTC(), limiter: AttemptLimiter = AttemptLimiter(), importToken: ImportToken? = null): World {
        val db = Database.dataSource("jdbc:h2:mem:${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)
        Database.migrate(db)
        val local = ClipCatalog.fromResources()
        val store = FakeStore()
        val seed = JdbcClipRepository(db)
        local.clips.forEach {
            seed.save(it.withAudioKey(), ClipCatalog.EXERCISE, "speaking", "en", "CC0-1.0")
            store.objects["listen-repeat/audio/${it.id}.mp3"] = ObjectUpload("listen-repeat/audio/${it.id}.mp3", local.audio(it.id)!!, "audio/mpeg", "x")
        }
        val catalog = ClipCatalog.fromRepository(seed, CDN)
        val repo = JdbcClipAdminRepository(db)
        val audit = JdbcAuditLog(db)
        val gotrue = FakeGoTrue(::sign)
        val sessions = AdminSessions(clock)
        val listening = JdbcListeningRepository(db)
        val speaking = JdbcSpeakingRepository(db)
        val plans = app.examelon.server.data.jdbc.JdbcPlanRepository(db)
        val accounts = FakeAccounts()
        val profiles = app.examelon.server.data.jdbc.JdbcProfileRepository(db)
        val results = app.examelon.server.data.jdbc.JdbcResultsRepository(db)
        val planAdmin = app.examelon.server.domain.plan.PlanAdmin(plans, audit, accounts)
        val adminConfig = AdminConfig.parse(ADMIN_EMAIL)
        val deps = AdminDeps(
            config = adminConfig, gotrue = gotrue, verifier = AdminTokenVerifier(auth), sessions = sessions, loginLimiter = limiter,
            listenRepeat = ListenRepeatAdmin(repo, audit, store, catalog, CDN), listening = ListeningAdmin(listening, audit, store, CDN), speaking = SpeakingAdmin(speaking, audit), plans = planAdmin, users = app.examelon.server.domain.users.UserAdmin(accounts, planAdmin, profiles, results, audit, FakeAccountAdmin(accounts), adminConfig::isAdmin), audit = audit,
            system = { SystemDto("test", "now", 1, 1, 1, CheckDto(true), CheckDto(true), CheckDto(true), CheckDto(true), 1, sessions.activeCount(), true) },
            publicBaseUrl = CDN, importToken = importToken,
            exercises = app.examelon.server.domain.exercises.ExerciseAdmin(app.examelon.server.data.jdbc.JdbcExerciseRepository(db), audit),
        )
        return World(gotrue, store, catalog, deps, repo, listening, speaking, plans, accounts, profiles, results)
    }

    private fun ApplicationTestBuilder.start(w: World) = application { module(auth, w.catalog, null, w.deps, listening = w.listening, speaking = w.speaking, plans = w.plans, cdnBaseUrl = CDN) }

    private fun ApplicationTestBuilder.browser(): HttpClient = createClient {
        install(HttpCookies)
        defaultRequest { header("X-Examelon-Admin", "1") }
    }

    private suspend fun HttpClient.login(w: World, email: String = ADMIN_EMAIL, password: String = "pw"): HttpResponse =
        post("/admin/api/login") { contentType(ContentType.Application.Json); setBody("""{"email":"$email","password":"$password"}""") }

    /** Goes through password and authenticator code, like the dashboard does. */
    private suspend fun HttpClient.signInAsAdmin(w: World) {
        w.gotrue.users[ADMIN_EMAIL] ?: w.gotrue.addUser(ADMIN_EMAIL, "pw")
        val first = json.parseToJsonElement(login(w).bodyAsText()).jsonObject
        val factorId = if (first["next"]!!.jsonPrimitive.content == "mfa_enroll") {
            json.parseToJsonElement(post("/admin/api/mfa/enroll").bodyAsText()).jsonObject["factorId"]!!.jsonPrimitive.content
        } else first["factorId"]!!.jsonPrimitive.content
        val verified = post("/admin/api/mfa/verify") { contentType(ContentType.Application.Json); setBody("""{"factorId":"$factorId","code":"$GOOD_CODE"}""") }
        assertEquals(HttpStatusCode.OK, verified.status, verified.bodyAsText())
    }

    /** A learner signed in to the app (no second factor: that is only for the dashboard). */
    private fun learnerToken() = sign("learner-1", "learner@example.com", "aal1", "sess-learner")

    private fun mp3(id: String) = ClipCatalog.fromResources().audio(id)!!

    /** The app's clip list is served in batches: walk them all and return the ids as one text. */
    private suspend fun HttpClient.allPublicClips(): String {
        val ids = StringBuilder()
        var offset: Int? = 0
        while (offset != null) {
            val page = Json.parseToJsonElement(get("/v1/listen-repeat/clips?seed=1&limit=50&offset=$offset").bodyAsText()).jsonObject
            ids.append(page.getValue("clips").toString())
            offset = page["nextOffset"]?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.jsonPrimitive?.int
        }
        return ids.toString()
    }

    private suspend fun HttpClient.upload(bytes: ByteArray, text: String, accent: String = "Scotland", extra: Map<String, String> = emptyMap()): HttpResponse =
        submitFormWithBinaryData("/admin/api/listen-repeat/clips", formData {
            append("text", text); append("accent", accent); extra.forEach { (k, v) -> append(k, v) }
            append("file", bytes, Headers.build { append(HttpHeaders.ContentType, "audio/mpeg"); append(HttpHeaders.ContentDisposition, "filename=\"my clip.mp3\"") })
        })

    @Test
    fun theDashboardIsLockedDownAndOffWhenNotConfigured() = testApplication {
        val w = world(); start(w)
        val page = client.get("/admin")
        assertEquals(HttpStatusCode.OK, page.status)
        assertTrue(page.bodyAsText().contains("Examelon admin"))
        val csp = page.headers["Content-Security-Policy"]!!
        assertTrue("script-src 'self'" in csp && "frame-ancestors 'none'" in csp && "'unsafe-inline'" !in csp, csp)
        assertEquals("no-store", page.headers["Cache-Control"])
        assertEquals("DENY", page.headers["X-Frame-Options"])
        assertEquals(HttpStatusCode.OK, client.get("/admin/assets/admin.js").status)
    }

    /**
     * A browser sends `Origin` even for the page's own module script and for its own POSTs, and the CORS plugin answers
     * 403 to origins it does not know. That once left the dashboard as a blank page in production.
     */
    @Test
    fun theDashboardWorksWhenTheBrowserSendsItsOwnOrigin() = testApplication {
        val w = world()
        application { module(auth, w.catalog, null, w.deps, selfOrigin = "https://api.test/", corsOrigins = "https://app.example.com") }
        val own = "https://api.test"
        assertEquals(HttpStatusCode.OK, client.get("/admin/assets/admin.js") { header(HttpHeaders.Origin, own) }.status, "own module script")
        assertEquals(HttpStatusCode.OK, client.get("/admin") { header(HttpHeaders.Origin, own) }.status, "own page")
        assertEquals(HttpStatusCode.OK, client.get("/admin/assets/admin.js") { header(HttpHeaders.Origin, "https://app.example.com") }.status, "the web app is still allowed")
        assertEquals(HttpStatusCode.Forbidden, client.get("/admin/assets/admin.js") { header(HttpHeaders.Origin, "https://evil.example") }.status, "strangers are not")
        // Its own POST reaches the login handler: a refusal from the app, not from CORS.
        val login = client.post("/admin/api/login") {
            header(HttpHeaders.Origin, own); header(HttpHeaders.Host, "api.test"); header("X-Forwarded-Proto", "https"); header("X-Examelon-Admin", "1")
            contentType(ContentType.Application.Json); setBody("""{"email":"a@b.c","password":"x"}""")
        }
        assertEquals(HttpStatusCode.Unauthorized, login.status)
        assertTrue(login.bodyAsText().contains("Wrong e-mail or password"))
        // Another site cannot do the same.
        val cross = client.post("/admin/api/login") {
            header(HttpHeaders.Origin, "https://evil.example"); header("X-Examelon-Admin", "1")
            contentType(ContentType.Application.Json); setBody("""{"email":"a@b.c","password":"x"}""")
        }
        assertEquals(HttpStatusCode.Forbidden, cross.status)
    }

    @Test
    fun withoutConfigurationThereIsNoDashboardAtAll() = testApplication {
        application { module(auth, ClipCatalog.fromResources(), null, null) }
        assertEquals(HttpStatusCode.NotFound, client.get("/admin").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/admin/api/features").status)
    }

    @Test
    fun dataIsClosedToAnonymousVisitors() = testApplication {
        val w = world(); start(w)
        val c = browser()
        for (path in listOf("/admin/api/features", "/admin/api/system", "/admin/api/audit", "/admin/api/listen-repeat/clips", "/admin/api/listen-repeat/summary", "/admin/api/session", "/admin/api/openapi.yaml", "/admin/api/exercises/task-types")) {
            assertEquals(HttpStatusCode.Unauthorized, c.get(path).status, path)
        }
    }

    @Test
    fun theDashboardGetsTheTaskTypeNamesLearnersSee() = testApplication {
        val w = world(); start(w)
        val c = browser()
        c.signInAsAdmin(w)
        val types = json.parseToJsonElement(c.get("/admin/api/exercises/task-types").bodyAsText()).jsonObject
        assertEquals("Dictation", types["listen_write"]!!.jsonObject["dictation"]!!.jsonObject["title"]!!.jsonPrimitive.content)
        assertTrue("listening" in types)
    }

    @Test
    fun apiDocsAreServedToSignedInAdminsOnly() = testApplication {
        val w = world(); start(w)
        val c = browser()
        // The page and Swagger UI itself are public files, with a CSP that only here allows inline styles.
        val page = c.get("/admin/docs")
        assertEquals(HttpStatusCode.OK, page.status)
        assertTrue(page.bodyAsText().contains("swagger-ui-bundle.js"))
        assertTrue("style-src 'self' 'unsafe-inline'" in page.headers["Content-Security-Policy"]!!)
        assertTrue("'unsafe-inline'" !in c.get("/admin").headers["Content-Security-Policy"]!!)
        assertEquals(HttpStatusCode.OK, c.get("/admin/docs/ui/swagger-ui-bundle.js").status)
        assertEquals(HttpStatusCode.OK, c.get("/admin/assets/docs.js").status)
        // The description of the API is not.
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/openapi.yaml").status)
        c.signInAsAdmin(w)
        val spec = c.get("/admin/api/openapi.yaml")
        assertEquals(HttpStatusCode.OK, spec.status)
        val text = spec.bodyAsText()
        assertTrue(text.startsWith("openapi: 3.0.3"))
        for (path in listOf("/health", "/v1/me", "/v1/listen-repeat/clips", "/admin/api/system", "/admin/api/listen-repeat/clips/{id}")) assertTrue("  $path:" in text, path)
    }

    @Test
    fun wrongPasswordUnknownUserNonAdminAndUnconfirmedAllLookTheSame() = testApplication {
        val w = world(); start(w)
        w.gotrue.addUser(ADMIN_EMAIL, "pw")
        w.gotrue.addUser("learner@example.com", "pw")
        w.gotrue.addUser("new@example.com", "pw", confirmed = false)
        val c = browser()
        val answers = listOf(
            c.login(w, ADMIN_EMAIL, "wrong"), c.login(w, "nobody@example.com", "pw"), c.login(w, "learner@example.com", "pw"), c.login(w, "new@example.com", "pw"),
        )
        answers.forEach { assertEquals(HttpStatusCode.Unauthorized, it.status) }
        assertEquals(1, answers.map { it.bodyAsText() }.toSet().size, "every refusal must read the same")
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/session").status)
    }

    @Test
    fun anAdminNeedsTheAuthenticatorCodeBeforeAnythingOpens() = testApplication {
        val w = world(); start(w)
        w.gotrue.addUser(ADMIN_EMAIL, "pw")
        val c = browser()
        assertEquals("mfa_enroll", json.parseToJsonElement(c.login(w).bodyAsText()).jsonObject["next"]!!.jsonPrimitive.content)
        // Password alone opens nothing.
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/features").status)
        val factor = json.parseToJsonElement(c.post("/admin/api/mfa/enroll").bodyAsText()).jsonObject["factorId"]!!.jsonPrimitive.content
        val wrong = c.post("/admin/api/mfa/verify") { contentType(ContentType.Application.Json); setBody("""{"factorId":"$factor","code":"000000"}""") }
        assertEquals(HttpStatusCode.Unauthorized, wrong.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/features").status)
        val right = c.post("/admin/api/mfa/verify") { contentType(ContentType.Application.Json); setBody("""{"factorId":"$factor","code":"$GOOD_CODE"}""") }
        assertEquals(HttpStatusCode.OK, right.status)
        assertEquals(HttpStatusCode.OK, c.get("/admin/api/features").status)
        assertEquals(ADMIN_EMAIL, json.parseToJsonElement(c.get("/admin/api/session").bodyAsText()).jsonObject["email"]!!.jsonPrimitive.content)
    }

    @Test
    fun theNextSignInAsksForTheCodeInsteadOfEnrollingAgain() = testApplication {
        val w = world(); start(w)
        browser().signInAsAdmin(w)
        val again = json.parseToJsonElement(browser().login(w).bodyAsText()).jsonObject
        assertEquals("mfa_verify", again["next"]!!.jsonPrimitive.content)
        assertNotNull(again["factorId"])
    }

    @Test
    fun aTokenWithoutTheSecondFactorOrForAStrangerIsRefused() = testApplication {
        val w = world(); start(w)
        val raw = createClient { defaultRequest { header("X-Examelon-Admin", "1") } }
        suspend fun asToken(token: String) = raw.get("/admin/api/features") { header(HttpHeaders.Cookie, "exl_admin=$token") }.status
        assertEquals(HttpStatusCode.Unauthorized, asToken(sign("u1", ADMIN_EMAIL, "aal1", "s1")), "password only")
        assertEquals(HttpStatusCode.Forbidden, asToken(sign("u2", "stranger@example.com", "aal2", "s2")), "not on the list")
        assertEquals(HttpStatusCode.Unauthorized, asToken(sign("u1", ADMIN_EMAIL, "aal2", "s3", Instant.now().minusSeconds(120))), "expired")
        assertEquals(HttpStatusCode.OK, asToken(sign("u1", ADMIN_EMAIL, "aal2", "s4")), "the real thing")
        val forged = JWT.create().withKeyId("k").withIssuer(ISSUER).withAudience("authenticated").withSubject("u1").withClaim("email", ADMIN_EMAIL)
            .withClaim("aal", "aal2").withClaim("session_id", "s5").withExpiresAt(Instant.now().plusSeconds(60)).sign(Algorithm.HMAC256("guess"))
        assertEquals(HttpStatusCode.Unauthorized, asToken(forged), "signed with another key")
        assertEquals(HttpStatusCode.Unauthorized, asToken(sign("u1", ADMIN_EMAIL, "aal2", "s6").dropLast(3) + "abc"), "tampered")
    }

    @Test
    fun aFreshInstallStartsWithAnEmptyCatalogAndFillsUp() = testApplication {
        val db = Database.dataSource("jdbc:h2:mem:${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)
        Database.migrate(db)
        val catalog = ClipCatalog.fromRepository(JdbcClipRepository(db), CDN)
        assertEquals(0, catalog.clips.size)
        JdbcClipRepository(db).save(ClipCatalog.fromResources()["lr-001"]!!.withAudioKey(), ClipCatalog.EXERCISE, "speaking", "en", "CC0-1.0")
        catalog.refresh()
        assertEquals(1, catalog.clips.size)
    }

    @Test
    fun aMistypedBucketNameIsRecognised() {
        val valid = app.examelon.server.data.storage.R2Storage.BUCKET_NAME
        assertTrue(valid.matches("examelon-content"))
        assertTrue(valid.matches("a1b"))
        for (bad in listOf("examelon-content)", "Examelon", "examelon content", "ab", "-abc", "abc-", "exa_melon", "")) assertFalse(valid.matches(bad), "[$bad]")
    }

    @Test
    fun adminEmailsAreMatchedIgnoringCase() {
        val config = AdminConfig.parse(" Boss@Example.com ; other@example.com ")
        assertTrue(config.isAdmin("BOSS@example.com"))
        assertTrue(config.isAdmin("other@example.com"))
        assertFalse(config.isAdmin("boss@example.org"))
        assertFalse(config.isAdmin(null))
        assertEquals(0, AdminConfig.parse(null).adminCount)
    }

    @Test
    fun writesWithoutOurHeaderOrFromAnotherSiteAreBlocked() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val bare = createClient { install(HttpCookies) }   // no X-Examelon-Admin header
        assertEquals(HttpStatusCode.Forbidden, bare.post("/admin/api/listen-repeat/refresh").status)
        val crossSite = c.post("/admin/api/listen-repeat/refresh") { header(HttpHeaders.Origin, "https://evil.example") }
        assertEquals(HttpStatusCode.Forbidden, crossSite.status)
        assertEquals(HttpStatusCode.Forbidden, c.post("/admin/api/listen-repeat/refresh") { header(HttpHeaders.Origin, "http://localhost.evil.example") }.status, "look-alike host")
        assertEquals(HttpStatusCode.Forbidden, c.post("/admin/api/listen-repeat/refresh") { header(HttpHeaders.Origin, "https://localhost") }.status, "wrong scheme")
        assertEquals(HttpStatusCode.Forbidden, c.post("/admin/api/listen-repeat/refresh") { header(HttpHeaders.Origin, "null") }.status, "sandboxed page")
        assertEquals(HttpStatusCode.OK, c.post("/admin/api/listen-repeat/refresh") { header(HttpHeaders.Origin, "http://localhost") }.status)
        // Cross-origin browsers may not even ask: the preflight is not granted for our header.
        val preflight = client.request("/admin/api/listen-repeat/refresh") {
            method = HttpMethod.Options
            header(HttpHeaders.Origin, "https://evil.example"); header("Access-Control-Request-Method", "POST"); header("Access-Control-Request-Headers", "x-examelon-admin")
        }
        assertNull(preflight.headers["Access-Control-Allow-Origin"])
    }

    @Test
    fun guessingPasswordsOrCodesIsStopped() = testApplication {
        val w = world(); start(w)
        w.gotrue.addUser(ADMIN_EMAIL, "pw")
        val c = browser()
        repeat(5) { assertEquals(HttpStatusCode.Unauthorized, c.login(w, ADMIN_EMAIL, "nope$it").status) }
        assertEquals(HttpStatusCode.TooManyRequests, c.login(w, ADMIN_EMAIL, "pw").status, "even the right password waits")
    }

    @Test
    fun signingOutEndsTheSessionEverywhere() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val token = (w.gotrue.users[ADMIN_EMAIL]!!.let { sign(it.id, it.email, "aal2", "sess-" + it.id) })
        val raw = createClient { defaultRequest { header("X-Examelon-Admin", "1") } }
        assertEquals(HttpStatusCode.OK, raw.get("/admin/api/features") { header(HttpHeaders.Cookie, "exl_admin=$token") }.status)
        assertEquals(HttpStatusCode.NoContent, c.post("/admin/api/logout").status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/features").status)
        assertEquals(HttpStatusCode.Unauthorized, raw.get("/admin/api/features") { header(HttpHeaders.Cookie, "exl_admin=$token") }.status, "a copied token is dead too")
        assertEquals(1, w.gotrue.signedOut.size)
    }

    @Test
    fun aSessionEndsAfterIdleTimeOrTooManyHours() {
        val start = Instant.parse("2026-01-01T00:00:00Z")
        var now = start
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = now
        }
        val sessions = AdminSessions(clock)
        assertTrue(sessions.touch("a"))
        now = now.plus(Duration.ofMinutes(29)); assertTrue(sessions.touch("a"))
        now = now.plus(Duration.ofMinutes(31)); assertFalse(sessions.touch("a"), "idle for 31 minutes")
        assertFalse(sessions.touch("a"), "stays dead")

        now = start
        assertTrue(sessions.touch("b"))
        // Used every 20 minutes without a break: fine for 12 hours, then over.
        while (now.isBefore(start.plus(Duration.ofHours(12)).minusSeconds(1200))) {
            now = now.plus(Duration.ofMinutes(20)); assertTrue(sessions.touch("b"), "still inside 12 hours at $now")
        }
        now = start.plus(Duration.ofHours(12)).plusSeconds(60)
        assertFalse(sessions.touch("b"), "12 hours is the limit even when used constantly")
        sessions.revoke("c"); assertFalse(sessions.touch("c"), "revoked sessions stay revoked")
    }

    @Test
    fun theFeatureOverviewDescribesTheContent() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val cards = json.parseToJsonElement(c.get("/admin/api/features").bodyAsText()).jsonArray
        assertEquals(listOf("listen-repeat", "listening", "speaking", "grammar", "vocabulary", "reading", "listen_write", "read_write", "writing"), cards.map { it.jsonObject["id"]!!.jsonPrimitive.content })
        val s = json.parseToJsonElement(c.get("/admin/api/listen-repeat/summary").bodyAsText()).jsonObject
        assertEquals(200, s["total"]!!.jsonPrimitive.int)
        assertEquals(200, s["active"]!!.jsonPrimitive.int)
        assertEquals(200, s["storageObjects"]!!.jsonPrimitive.int)
        assertTrue(s["byAccent"]!!.jsonArray.size >= 15)
        assertTrue(s["rules"]!!.jsonArray.isNotEmpty())
        val sys = json.parseToJsonElement(c.get("/admin/api/system").bodyAsText()).jsonObject
        assertEquals("test", sys["version"]!!.jsonPrimitive.content)
    }

    @Test
    fun clipsCanBeSearchedFilteredSortedAndPaged() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        fun page(q: String) = json.parseToJsonElement(runBlocking { c.get("/admin/api/listen-repeat/clips$q").bodyAsText() }).jsonObject
        val first = page("?pageSize=10")
        assertEquals(200, first["total"]!!.jsonPrimitive.int)
        assertEquals(10, first["items"]!!.jsonArray.size)
        assertEquals("lr-001", first["items"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("lr-011", page("?pageSize=10&page=2")["items"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("lr-200", page("?sort=id&dir=desc&pageSize=1")["items"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        val canada = page("?accent=Canada&pageSize=100")
        assertEquals(29, canada["total"]!!.jsonPrimitive.int)
        assertTrue(canada["items"]!!.jsonArray.all { it.jsonObject["accent"]!!.jsonPrimitive.content == "Canada" })
        assertEquals(1, page("?q=lr-077")["total"]!!.jsonPrimitive.int)
        assertEquals(0, page("?q=%25%27%3B%20DROP%20TABLE%20clips%3B--")["total"]!!.jsonPrimitive.int, "wildcards and quotes are plain text")
        assertEquals(200, page("?q=")["total"]!!.jsonPrimitive.int)
        val item = first["items"]!!.jsonArray[0].jsonObject
        assertTrue(item["audioUrl"]!!.jsonPrimitive.content.startsWith("$CDN/listen-repeat/audio/"))
    }

    @Test
    fun uploadingAClipPutsItInTheBucketTheDatabaseAndTheApps() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val bytes = mp3("lr-005") + ByteArray(0)
        // Make the audio unique so it is not a duplicate of the seeded clip.
        val res = c.upload(bytes, "  A brand new sentence, spoken slowly.  ", "Scotland")
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        val clip = json.parseToJsonElement(res.bodyAsText()).jsonObject
        assertEquals("lr-201", clip["id"]!!.jsonPrimitive.content)
        assertEquals("A brand new sentence, spoken slowly.", clip["text"]!!.jsonPrimitive.content)
        assertEquals("medium", clip["length"]!!.jsonPrimitive.content)
        assertEquals("CC0-1.0", clip["license"]!!.jsonPrimitive.content)
        assertEquals(ADMIN_EMAIL, clip["updatedBy"]!!.jsonPrimitive.content)
        val stored = w.store.objects["listen-repeat/audio/lr-201.mp3"]!!
        assertEquals("audio/mpeg", stored.contentType)
        assertEquals("public, max-age=31536000, immutable", stored.cacheControl)
        assertEquals("Scotland", stored.metadata["accent"])
        assertEquals("medium", stored.metadata["length"])
        assertEquals("my_clip.mp3", stored.metadata["source-clip"], "the file name is made safe")
        assertEquals(201, w.catalog.clips.size, "the apps see it at once")
        assertTrue(client.allPublicClips().contains("lr-201"))
    }

    @Test
    fun uploadsAreChecked() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val before = w.store.objects.size
        assertEquals(HttpStatusCode.BadRequest, c.upload("not an mp3 at all".toByteArray(), "Some sentence here").status, "not audio")
        assertEquals(HttpStatusCode.PayloadTooLarge, c.upload(ByteArray(3 * 1024 * 1024), "Some sentence here").status, "far too big")
        assertEquals(HttpStatusCode.BadRequest, c.upload(ByteArray(2 * 1024 * 1024 + 10), "Some sentence here").status, "a little too big")
        assertEquals(HttpStatusCode.BadRequest, c.upload(ByteArray(300_000), "Some sentence here").status, "bigger than a form field but not audio")
        assertEquals(HttpStatusCode.BadRequest, c.upload(mp3("lr-001"), "no").status, "sentence too short")
        assertEquals(HttpStatusCode.BadRequest, c.upload(mp3("lr-001"), "Fine sentence here", "<script>").status, "accent")
        assertEquals(HttpStatusCode.BadRequest, c.upload(mp3("lr-001"), "Fine sentence here", "Scotland", mapOf("license" to "x\ny")).status, "license")
        assertEquals(HttpStatusCode.BadRequest, c.submitFormWithBinaryData("/admin/api/listen-repeat/clips", formData { append("text", "Fine sentence"); append("accent", "Wales") }).status, "no file")
        assertEquals(before, w.store.objects.size, "a refused upload leaves nothing behind")
        assertEquals(200, w.clips.stats("listen-repeat").total)
        val first = c.upload(mp3("lr-002"), "A genuinely new sentence")
        assertEquals(HttpStatusCode.Created, first.status)
        assertEquals(HttpStatusCode.Conflict, c.upload(mp3("lr-002"), "A different sentence entirely").status, "same audio twice")
        assertEquals(HttpStatusCode.Conflict, c.upload(mp3("lr-003"), "a GENUINELY new sentence!").status, "same sentence twice")
        assertEquals(HttpStatusCode.Created, c.upload(mp3("lr-003"), "a GENUINELY new sentence!", extra = mapOf("allowDuplicateText" to "true")).status)
    }

    @Test
    fun aClipIsARealRecordingUnlessSaidOtherwiseAndTheVoiceCanBeChanged() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals("human", w.catalog["lr-001"]!!.voice, "the seeded clips are real recordings")
        val made = c.upload(mp3("lr-006"), "A generated sentence for the test.", extra = mapOf("voice" to "synthetic"))
        assertEquals(HttpStatusCode.Created, made.status, made.bodyAsText())
        val id = json.parseToJsonElement(made.bodyAsText()).jsonObject["id"]!!.jsonPrimitive.content
        assertEquals("synthetic", json.parseToJsonElement(made.bodyAsText()).jsonObject["voice"]!!.jsonPrimitive.content)
        assertTrue(w.catalog[id]!!.synthetic, "the apps and the placement test see it at once")
        val back = c.patch("/admin/api/listen-repeat/clips/$id") { contentType(ContentType.Application.Json); setBody("""{"voice":"human"}""") }
        assertEquals(HttpStatusCode.OK, back.status, back.bodyAsText())
        assertEquals("human", w.catalog[id]!!.voice)
        assertEquals(HttpStatusCode.BadRequest, c.patch("/admin/api/listen-repeat/clips/$id") { contentType(ContentType.Application.Json); setBody("""{"voice":"robot"}""") }.status)
        assertEquals(HttpStatusCode.BadRequest, c.upload(mp3("lr-007"), "Another fine sentence here.", extra = mapOf("voice" to "robot")).status)
    }

    @Test
    fun editingRecomputesTheLengthAndIsVisibleToTheApps() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val edited = c.patch("/admin/api/listen-repeat/clips/lr-001") { contentType(ContentType.Application.Json); setBody("""{"text":"Hi there.","accent":"Wales"}""") }
        assertEquals(HttpStatusCode.OK, edited.status, edited.bodyAsText())
        val body = json.parseToJsonElement(edited.bodyAsText()).jsonObject
        assertEquals("short", body["length"]!!.jsonPrimitive.content)
        assertEquals(2, body["wordCount"]!!.jsonPrimitive.int)
        assertEquals("Wales", w.catalog["lr-001"]!!.accent)
        assertEquals(HttpStatusCode.NotFound, c.patch("/admin/api/listen-repeat/clips/lr-999") { contentType(ContentType.Application.Json); setBody("""{"text":"Hi there."}""") }.status)
        assertEquals(HttpStatusCode.BadRequest, c.patch("/admin/api/listen-repeat/clips/lr-001") { contentType(ContentType.Application.Json); setBody("""{"text":"x"}""") }.status)
        assertEquals(HttpStatusCode.BadRequest, c.patch("/admin/api/listen-repeat/clips/..%2F..%2Fetc") { contentType(ContentType.Application.Json); setBody("""{"text":"Hi there."}""") }.status)
    }

    @Test
    fun hidingAClipTakesItOutOfTheAppsButKeepsIt() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val hide = c.post("/admin/api/listen-repeat/clips/active") { contentType(ContentType.Application.Json); setBody("""{"ids":["lr-001","lr-002"],"active":false}""") }
        assertEquals(2, json.parseToJsonElement(hide.bodyAsText()).jsonObject["changed"]!!.jsonPrimitive.int)
        assertEquals(198, w.catalog.clips.size)
        assertFalse(client.allPublicClips().contains("lr-001"))
        assertTrue(w.store.exists("listen-repeat/audio/lr-001.mp3"), "hiding is not deleting")
        assertEquals(1, json.parseToJsonElement(c.get("/admin/api/listen-repeat/clips?active=false&pageSize=1").bodyAsText()).jsonObject["items"]!!.jsonArray.size)
        assertEquals(2, json.parseToJsonElement(c.get("/admin/api/listen-repeat/clips?active=false").bodyAsText()).jsonObject["total"]!!.jsonPrimitive.int)
        c.post("/admin/api/listen-repeat/clips/active") { contentType(ContentType.Application.Json); setBody("""{"ids":["lr-001","lr-002"],"active":true}""") }
        assertEquals(200, w.catalog.clips.size)
        assertEquals(HttpStatusCode.BadRequest, c.post("/admin/api/listen-repeat/clips/active") { contentType(ContentType.Application.Json); setBody("""{"ids":[],"active":false}""") }.status)
    }

    @Test
    fun deletingRemovesTheRowAndTheFileAndNeedsTheIdTyped() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.PreconditionFailed, c.delete("/admin/api/listen-repeat/clips/lr-010").status)
        assertEquals(HttpStatusCode.PreconditionFailed, c.delete("/admin/api/listen-repeat/clips/lr-010") { header("X-Confirm-Delete", "lr-011") }.status)
        assertEquals(200, w.catalog.clips.size)
        val done = c.delete("/admin/api/listen-repeat/clips/lr-010") { header("X-Confirm-Delete", "lr-010") }
        assertEquals(HttpStatusCode.OK, done.status, done.bodyAsText())
        assertTrue(json.parseToJsonElement(done.bodyAsText()).jsonObject["objectDeleted"]!!.jsonPrimitive.content.toBoolean())
        assertNull(w.clips.get("lr-010"), "row gone")
        assertFalse(w.store.exists("listen-repeat/audio/lr-010.mp3"), "file gone")
        assertEquals(199, w.catalog.clips.size)
        assertEquals(HttpStatusCode.NotFound, c.delete("/admin/api/listen-repeat/clips/lr-010") { header("X-Confirm-Delete", "lr-010") }.status)
    }

    @Test
    fun ifTheFileCannotBeDeletedTheClipIsStillGoneAndTheAdminIsTold() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        w.store.failDeletes = true
        val done = c.delete("/admin/api/listen-repeat/clips/lr-020") { header("X-Confirm-Delete", "lr-020") }
        assertEquals(HttpStatusCode.OK, done.status)
        assertFalse(json.parseToJsonElement(done.bodyAsText()).jsonObject["objectDeleted"]!!.jsonPrimitive.content.toBoolean())
        assertNull(w.clips.get("lr-020"))
        assertTrue(c.get("/admin/api/audit").bodyAsText().contains("\\\"fileDeleted\\\":false"))
    }

    private suspend fun HttpClient.putAudio(id: String, bytes: ByteArray): HttpResponse = request("/admin/api/listen-repeat/clips/$id/audio") {
        method = HttpMethod.Put
        setBody(MultiPartFormDataContent(formData {
            append("file", bytes, Headers.build { append(HttpHeaders.ContentType, "audio/mpeg"); append(HttpHeaders.ContentDisposition, "filename=\"x.mp3\"") })
        }))
    }

    @Test
    fun replacingAudioUsesANewFileNameBecauseTheOldOneIsCachedForAYear() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val replaced = c.putAudio("lr-030", mp3("lr-031"))
        assertEquals(HttpStatusCode.OK, replaced.status, replaced.bodyAsText())
        val row = w.clips.get("lr-030")!!
        assertTrue(Regex("^listen-repeat/audio/lr-030-[0-9a-f]{8}\\.mp3$").matches(row.audioKey), row.audioKey)
        assertTrue(w.store.exists(row.audioKey))
        assertFalse(w.store.exists("listen-repeat/audio/lr-030.mp3"), "the old file is removed")
        assertEquals(row.audioKey, w.catalog["lr-030"]!!.audioKey)
        assertEquals(HttpStatusCode.Conflict, c.putAudio("lr-030", mp3("lr-031")).status, "the same audio again")
        assertEquals(HttpStatusCode.NotFound, c.putAudio("lr-999", mp3("lr-032")).status)
        assertEquals(HttpStatusCode.BadRequest, c.putAudio("lr-030", "garbage".toByteArray()).status)
    }

    @Test
    fun everythingAnAdminDoesIsInTheAuditLog() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.upload(mp3("lr-040"), "A sentence for the log")
        c.patch("/admin/api/listen-repeat/clips/lr-041") { contentType(ContentType.Application.Json); setBody("""{"accent":"Wales"}""") }
        c.post("/admin/api/listen-repeat/clips/active") { contentType(ContentType.Application.Json); setBody("""{"ids":["lr-042"],"active":false}""") }
        c.delete("/admin/api/listen-repeat/clips/lr-043") { header("X-Confirm-Delete", "lr-043") }
        c.post("/admin/api/listen-repeat/refresh")
        val log = json.parseToJsonElement(c.get("/admin/api/audit?pageSize=100").bodyAsText()).jsonObject["items"]!!.jsonArray.map { it.jsonObject }
        val actions = log.map { it["action"]!!.jsonPrimitive.content }
        for (a in listOf("login", "clip.create", "clip.edit", "clip.deactivate", "clip.delete", "catalog.refresh")) assertTrue(a in actions, "$a missing from $actions")
        assertTrue(log.all { it["actor"]!!.jsonPrimitive.content == ADMIN_EMAIL })
        assertEquals(1, json.parseToJsonElement(c.get("/admin/api/audit?action=clip.delete").bodyAsText()).jsonObject["total"]!!.jsonPrimitive.int)
        browser().login(w, ADMIN_EMAIL, "wrong")
        assertTrue(c.get("/admin/api/audit?action=login.denied").bodyAsText().contains("login.denied"))
    }

    @Test
    fun mp3DurationMatchesWhatTheDatasetSays() {
        val catalog = ClipCatalog.fromResources()
        for (clip in catalog.clips.take(60)) {
            val ms = Mp3.durationMs(catalog.audio(clip.id)!!)
            assertNotNull(ms, clip.id)
            assertTrue(kotlin.math.abs(ms - clip.durationMs) <= 250, "${clip.id}: read $ms ms, dataset says ${clip.durationMs} ms")
        }
        assertNull(Mp3.durationMs(ByteArray(0)))
        assertNull(Mp3.durationMs("RIFF....WAVEfmt ".toByteArray() + ByteArray(2000)))
        assertNull(Mp3.durationMs(ByteArray(5000) { 0x41 }))
    }

    /**
     * Not a test: with ADMIN_HARNESS_PORT set, serves the dashboard on that port (in-memory database, fake storage and
     * fake Supabase Auth with the code 123456) until the file named by ADMIN_HARNESS_STOP appears, so the page can be
     * driven by a real DOM. Without the variable it does nothing.
     */
    @Test
    fun dashboardHarness() {
        val port = System.getenv("ADMIN_HARNESS_PORT")?.toIntOrNull() ?: return
        val stop = java.io.File(requireNotNull(System.getenv("ADMIN_HARNESS_STOP")))
        val w = world(); w.gotrue.addUser(ADMIN_EMAIL, "pw")
        val server = io.ktor.server.engine.embeddedServer(io.ktor.server.netty.Netty, port = port) { module(auth, w.catalog, null, w.deps, selfOrigin = System.getenv("ADMIN_HARNESS_SELF"), corsOrigins = "https://app.example.com") }.start(wait = false)
        try { while (!stop.exists()) Thread.sleep(200) } finally { server.stop(0, 0) }
    }

    // ───────────── listening content ─────────────

    private fun bundleJson(audio: String = "a.m4a", durationMs: Int = 2000, explanation: String = "Because.") =
        """{"passages":[{"id":"p1","taskType":"listen_comprehension","title":"T","accent":"UK","cefrLevel":"B1",
        "transcript":[{"text":"Hello there.","speaker":"A","startMs":0,"endMs":1500}],"audio":"$audio","durationMs":$durationMs,
        "questions":[{"id":"q1","engine":"MULTIPLE_CHOICE","prompt":"?","options":[{"id":"a","text":"A"},{"id":"b","text":"B"}],
        "key":{"correct":["a"]},"explanation":"$explanation","evidence":{"startMs":0,"endMs":1500}}]}],
        "tests":[{"id":"t1","exam":"pte_academic","title":"Test","kind":"mini","parts":[{"passageId":"p1","title":"Part 1"}]}]}"""

    /** Looks like an MP4 audio file to the checks: an "ftyp" box after the size. */
    private fun m4a(seed: Int) = ByteArray(2000) { (it + seed).toByte() }.also { "ftypM4A ".encodeToByteArray().copyInto(it, 4) }

    private suspend fun HttpClient.importBundle(bundle: String, files: Map<String, ByteArray>, status: String? = null, extra: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        submitFormWithBinaryData("/admin/api/listening/import", formData {
            status?.let { append("status", it) }
            append("bundle", bundle.encodeToByteArray(), Headers.build { append(HttpHeaders.ContentType, "application/json"); append(HttpHeaders.ContentDisposition, "filename=\"listening.json\"") })
            files.forEach { (name, bytes) ->
                append("audio", bytes, Headers.build { append(HttpHeaders.ContentType, "audio/mp4"); append(HttpHeaders.ContentDisposition, "filename=\"$name\"") })
            }
        }, block = extra)

    private suspend fun HttpClient.setStatus(kind: String, id: String, status: String): HttpResponse =
        request("/admin/api/listening/$kind/$id/status") {
            method = HttpMethod.Patch; contentType(ContentType.Application.Json); setBody("""{"status":"$status"}""")
        }

    @Test
    fun listeningContentNeedsAnAdminSession() = testApplication {
        val w = world(); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/listening/tests").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1))).status)
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") })
    }

    @Test
    fun aBundleOfTestsOnlyUsesRecordingsOnTheServerAndATestKeepsItsStatus() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.Created, c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1))).status)
        c.setStatus("passages", "p1", "published"); c.setStatus("tests", "t1", "published")
        fun test(id: String, title: String, passage: String = "p1") =
            """{"id":"$id","exam":"pte_academic","title":"$title","kind":"mini","parts":[{"passageId":"$passage","title":"Part 1"}]}"""

        val res = c.importBundle("""{"passages":[],"tests":[${test("t1", "Renamed")},${test("t2", "New")}]}""", emptyMap())
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        assertEquals("Renamed", w.listening.test("t1")!!.title)
        assertEquals("published", w.listening.test("t1")!!.status, "importing again keeps a test's status")
        assertEquals("draft", w.listening.test("t2")!!.status, "a new test starts as a draft")

        val unknown = c.importBundle("""{"passages":[],"tests":[${test("t3", "Lost", "nope")}]}""", emptyMap())
        assertEquals(HttpStatusCode.BadRequest, unknown.status)
        assertTrue(unknown.bodyAsText().contains("unknown passage nope"))
        assertNull(w.listening.test("t3"))
    }

    @Test
    fun anImportedBundleStaysHiddenUntilItIsPublished() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val res = c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1)))
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        val summary = json.parseToJsonElement(res.bodyAsText()).jsonObject
        assertEquals("draft", summary["status"]!!.jsonPrimitive.content)
        assertEquals(1, summary["passages"]!!.jsonPrimitive.int)
        assertEquals(1, summary["questions"]!!.jsonPrimitive.int)

        val key = w.store.objects.keys.single { it.startsWith("listening/audio/p1-") }
        assertTrue(key.endsWith(".m4a"))
        assertEquals("audio/mp4", w.store.objects.getValue(key).contentType)
        assertEquals("public, max-age=31536000, immutable", w.store.objects.getValue(key).cacheControl)

        assertEquals("""{"tests":[]}""", client.get("/v1/listening/tests") { header(HttpHeaders.Authorization, "Bearer " + learnerToken()) }.bodyAsText(), "a draft is not served to learners")
        val listed = json.parseToJsonElement(c.get("/admin/api/listening/tests").bodyAsText()).jsonArray.single().jsonObject
        assertEquals(listOf("t1", "draft", "1"), listOf("id", "status", "questions").map { listed[it]!!.jsonPrimitive.content })

        // A test cannot go live before its recording does.
        val early = c.setStatus("tests", "t1", "published")
        assertEquals(HttpStatusCode.Conflict, early.status)
        assertTrue(early.bodyAsText().contains("Publish the recording p1 first"))
        assertEquals(HttpStatusCode.OK, c.setStatus("passages", "p1", "published").status)
        assertEquals(HttpStatusCode.OK, c.setStatus("tests", "t1", "published").status)

        val served = client.get("/v1/listening/tests/t1") { header(HttpHeaders.Authorization, "Bearer " + learnerToken()) }.bodyAsText()
        assertTrue(served.contains("$CDN/$key"), served)
        assertFalse(served.contains("explanation", ignoreCase = true), "still no answers before answering")

        // And a recording that live tests use cannot be pulled from under them.
        assertEquals(HttpStatusCode.Conflict, c.setStatus("passages", "p1", "retired").status)
        assertEquals(HttpStatusCode.OK, c.setStatus("tests", "t1", "retired").status)
        assertEquals(HttpStatusCode.OK, c.setStatus("passages", "p1", "retired").status)
        assertEquals("""{"tests":[]}""", client.get("/v1/listening/tests") { header(HttpHeaders.Authorization, "Bearer " + learnerToken()) }.bodyAsText())
        assertEquals(HttpStatusCode.BadRequest, c.setStatus("tests", "t1", "live").status)
        assertEquals(HttpStatusCode.NotFound, c.setStatus("tests", "nope", "draft").status)
    }

    @Test
    fun anImportCanPublishRightAway() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.Created, c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1)), status = "published").status)
        assertTrue(client.get("/v1/listening/tests") { header(HttpHeaders.Authorization, "Bearer " + learnerToken()) }.bodyAsText().contains("\"id\":\"t1\""))
    }

    @Test
    fun aBadImportStoresNothingAndSaysWhy() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        suspend fun refused(bundle: String, files: Map<String, ByteArray>, expected: String, status: String? = null) {
            val res = c.importBundle(bundle, files, status)
            assertEquals(HttpStatusCode.BadRequest, res.status, res.bodyAsText())
            assertTrue(res.bodyAsText().contains(expected), "${res.bodyAsText()} should mention $expected")
        }
        refused(bundleJson(explanation = ""), mapOf("a.m4a" to m4a(1)), "no explanation")
        refused(bundleJson(), emptyMap(), "was not uploaded")
        refused(bundleJson(), mapOf("a.m4a" to ByteArray(2000)), "not a valid M4A")
        refused(bundleJson(), mapOf("a.m4a" to ByteArray(10)), "too small")
        refused(bundleJson(audio = "a.exe"), mapOf("a.exe" to m4a(1)), "must be")
        refused(bundleJson(), mapOf("a.m4a" to m4a(1)), "status must be", status = "live")
        refused("not json", emptyMap(), "not valid")
        refused(bundleJson().replace("\"id\":\"p1\"", "\"id\":\"P 1\""), mapOf("a.m4a" to m4a(1)), "must be lowercase")
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") }, "nothing was uploaded")
        assertEquals(emptyList(), w.listening.allTests())
        assertEquals(emptyList(), w.listening.allPassages())
    }

    @Test
    fun anMp3IsCheckedAgainstItsRealLength() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val clip = mp3("lr-001")
        val real = Mp3.durationMs(clip)!!
        val tooLong = c.importBundle(bundleJson(audio = "a.mp3", durationMs = real + 5_000), mapOf("a.mp3" to clip))
        assertEquals(HttpStatusCode.BadRequest, tooLong.status)
        assertTrue(tooLong.bodyAsText().contains("plays for $real ms"))
        // The transcript timing has to fit, so give the line room inside the real length.
        val fits = bundleJson(audio = "a.mp3", durationMs = real).replace("\"endMs\":1500", "\"endMs\":${real - 100}")
        assertEquals(HttpStatusCode.Created, c.importBundle(fits, mapOf("a.mp3" to clip)).status)
        assertEquals("audio/mpeg", w.store.objects.entries.single { it.key.startsWith("listening/audio/p1-") }.value.contentType)
    }

    @Test
    fun importingAgainReplacesTheRecordingUnderANewNameAndRemovesTheOldOne() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1)))
        val first = w.store.objects.keys.single { it.startsWith("listening/audio/p1-") }
        assertEquals(HttpStatusCode.Created, c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(2))).status)
        val second = w.store.objects.keys.single { it.startsWith("listening/audio/p1-") }
        assertTrue(first != second, "a changed recording gets a new name, because the old one is cached for a year")
        assertEquals(1, w.listening.allPassages().size, "same id: updated, not duplicated")
        assertEquals(second, w.listening.passage("p1")!!.audioKey)
    }

    private fun withImage(name: String = "pic.jpg", alt: String? = "A bus shelter beside a road.") =
        bundleJson().replace(""""durationMs":2000,""", """"durationMs":2000,"image":"$name",${alt?.let { """"imageAlt":"$it",""" } ?: ""}""")

    private fun jpeg(size: Int = 2000) = ByteArray(size) { it.toByte() }.also { it[0] = 0xFF.toByte(); it[1] = 0xD8.toByte(); it[2] = 0xFF.toByte() }

    private suspend fun HttpClient.importWithImage(bundle: String, images: Map<String, ByteArray>): HttpResponse =
        submitFormWithBinaryData("/admin/api/listening/import", formData {
            append("bundle", bundle.encodeToByteArray(), Headers.build { append(HttpHeaders.ContentType, "application/json"); append(HttpHeaders.ContentDisposition, "filename=\"listening.json\"") })
            append("audio", m4a(1), Headers.build { append(HttpHeaders.ContentType, "audio/mp4"); append(HttpHeaders.ContentDisposition, "filename=\"a.m4a\"") })
            images.forEach { (name, bytes) -> append("image", bytes, Headers.build { append(HttpHeaders.ContentType, "image/jpeg"); append(HttpHeaders.ContentDisposition, "filename=\"$name\"") }) }
        })

    @Test
    fun aPictureIsStoredUnderAServerNameAndCheckedByItsBytes() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.BadRequest, c.importWithImage(withImage(alt = null), mapOf("pic.jpg" to jpeg())).status, "a picture needs its description")
        assertEquals(HttpStatusCode.BadRequest, c.importWithImage(withImage(), emptyMap()).status, "the file must be sent")
        assertEquals(HttpStatusCode.BadRequest, c.importWithImage(withImage(), mapOf("pic.jpg" to ByteArray(2000) { 0x41 })).status, "text renamed .jpg is not a picture")
        assertEquals(HttpStatusCode.BadRequest, c.importWithImage(withImage("../x.jpg"), mapOf("../x.jpg" to jpeg())).status, "the name is checked")
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") }, "nothing is stored when a check fails: ${w.store.objects.keys}")

        assertEquals(HttpStatusCode.Created, c.importWithImage(withImage(), mapOf("pic.jpg" to jpeg())).status)
        val key = w.store.objects.keys.single { it.startsWith("listening/images/p1-") }
        assertEquals(key, w.listening.passage("p1")!!.imageKey)
        assertEquals("A bus shelter beside a road.", w.listening.passage("p1")!!.imageAlt)
        assertEquals(HttpStatusCode.PayloadTooLarge, c.importWithImage(withImage(), mapOf("pic.jpg" to jpeg(700_000))).status)
    }

    // ───────────── the listening editor ─────────────

    private fun passageJson(id: String = "p9", audio: String = "n.m4a", durationMs: Int = 2000, extraQuestion: Boolean = false, title: String = "New recording") =
        """{"passages":[{"id":"$id","taskType":"listen_comprehension","title":"$title","accent":"UK","cefrLevel":"B1",
        "transcript":[{"text":"Hello there.","speaker":"A","startMs":0,"endMs":1500}],"audio":"$audio","durationMs":$durationMs,
        "questions":[{"id":"$id-1","engine":"MULTIPLE_CHOICE","prompt":"?","options":[{"id":"a","text":"A"},{"id":"b","text":"B"}],
        "key":{"correct":["a"]},"explanation":"Because.","evidence":{"startMs":0,"endMs":1500}}${if (extraQuestion) """,{"id":"$id-2","engine":"TRUE_FALSE_NG","prompt":"??","options":[{"id":"t","text":"True"},{"id":"f","text":"False"}],
        "key":{"correct":["t"]},"explanation":"Yes.","evidence":{"startMs":0,"endMs":1500}}""" else ""}]}],"tests":[]}"""

    private suspend fun HttpClient.savePassage(method: HttpMethod, path: String, bundle: String, files: Map<String, ByteArray> = emptyMap()): HttpResponse =
        request(path) {
            this.method = method
            setBody(MultiPartFormDataContent(formData {
                append("bundle", bundle.encodeToByteArray(), Headers.build { append(HttpHeaders.ContentType, "application/json"); append(HttpHeaders.ContentDisposition, "filename=\"p.json\"") })
                files.forEach { (name, bytes) -> append("audio", bytes, Headers.build { append(HttpHeaders.ContentType, "audio/mp4"); append(HttpHeaders.ContentDisposition, "filename=\"$name\"") }) }
            }))
        }

    private fun testJson(id: String = "t9", parts: String = """[{"passageId":"p9","title":"Part 1","replayLimit":1}]""", title: String = "A test") =
        """{"id":"$id","exam":"pte_academic","title":"$title","kind":"mini","timeLimitSec":300,"parts":$parts}"""

    private suspend fun HttpClient.sendJson(method: HttpMethod, path: String, body: String, extra: HttpRequestBuilder.() -> Unit = {}): HttpResponse =
        request(path) { this.method = method; contentType(ContentType.Application.Json); setBody(body); extra() }

    @Test
    fun theEditorNeedsAnAdminSession() = testApplication {
        val w = world(); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1))).status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/listening/passages/p9").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson()).status)
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") })
    }

    @Test
    fun aNewRecordingNeedsItsAudioAndStartsAsADraft() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.BadRequest, c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson()).status, "no audio file")
        val res = c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1)))
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        assertEquals("draft", w.listening.passage("p9")!!.status)
        assertEquals(1, w.store.objects.keys.count { it.startsWith("listening/audio/p9-") })
        assertEquals(HttpStatusCode.Conflict, c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1))).status, "same id again")
        val detail = c.get("/admin/api/listening/passages/p9").bodyAsText()
        assertTrue("\"key\"" in detail && "Because." in detail, "the editor sees keys and explanations")
        assertTrue(w.deps.audit.list(1, 20, null).items.any { it.action == "listening.passage.create" && it.target == "p9" })
    }

    @Test
    fun editingWithoutNewAudioKeepsTheFileAndRemovesDroppedQuestions() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val made = c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(extraQuestion = true), mapOf("n.m4a" to m4a(1)))
        assertEquals(HttpStatusCode.Created, made.status, made.bodyAsText())
        val key = w.listening.passage("p9")!!.audioKey
        assertEquals(2, w.listening.questionsOf(listOf("p9")).size)
        val res = c.savePassage(HttpMethod.Put, "/admin/api/listening/passages/p9", passageJson(title = "Renamed").replace("\"audio\":\"n.m4a\"", "\"audio\":\"keep\""))
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        assertEquals("Renamed", w.listening.passage("p9")!!.title)
        assertEquals(key, w.listening.passage("p9")!!.audioKey)
        assertEquals(1, w.listening.questionsOf(listOf("p9")).size)
        assertEquals(HttpStatusCode.NotFound, c.savePassage(HttpMethod.Put, "/admin/api/listening/passages/nope", passageJson(id = "nope")).status)
        assertEquals(HttpStatusCode.BadRequest, c.savePassage(HttpMethod.Put, "/admin/api/listening/passages/p9", passageJson(id = "other")).status, "path and content must agree")
    }

    @Test
    fun newAudioGetsANewNameAndTheOldFileGoes() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1)))
        val first = w.listening.passage("p9")!!.audioKey
        assertEquals(HttpStatusCode.OK, c.savePassage(HttpMethod.Put, "/admin/api/listening/passages/p9", passageJson(), mapOf("n.m4a" to m4a(2))).status)
        val second = w.listening.passage("p9")!!.audioKey
        assertTrue(first != second && !w.store.objects.containsKey(first) && w.store.objects.containsKey(second))
    }

    @Test
    fun theEditorAppliesTheSameQualityGateAsTheImport() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val badLevel = passageJson().replace("\"B1\"", "\"Z9\"")
        assertEquals(HttpStatusCode.BadRequest, c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", badLevel, mapOf("n.m4a" to m4a(1))).status)
        val noExplanation = passageJson().replace("Because.", "")
        assertEquals(HttpStatusCode.BadRequest, c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", noExplanation, mapOf("n.m4a" to m4a(1))).status)
        val keyNotAnOption = passageJson().replace("\"correct\":[\"a\"]", "\"correct\":[\"z\"]")
        assertEquals(HttpStatusCode.BadRequest, c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", keyNotAnOption, mapOf("n.m4a" to m4a(1))).status)
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") } && w.listening.passage("p9") == null, "nothing stored when a check fails")
    }

    @Test
    fun aQuestionIdCannotBeTakenFromAnotherRecording() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1)))
        val clash = passageJson(id = "p8").replace("p8-1", "p9-1")
        assertEquals(HttpStatusCode.Conflict, c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", clash, mapOf("n.m4a" to m4a(3))).status)
        assertEquals("p9", w.listening.question("p9-1")!!.passageId)
    }

    @Test
    fun aQuestionLearnersAnsweredCannotBeRemoved() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(extraQuestion = true), mapOf("n.m4a" to m4a(1)))
        c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson())
        w.listening.saveAttempt("learner-1", "t9", "practice", 0, 10, listOf(app.examelon.server.domain.listening.AnswerRecord("p9-2", listOf("t"), 1.0, 1.0)))
        assertEquals(HttpStatusCode.Conflict, c.savePassage(HttpMethod.Put, "/admin/api/listening/passages/p9", passageJson().replace("\"audio\":\"n.m4a\"", "\"audio\":\"keep\"")).status)
        assertEquals(2, w.listening.questionsOf(listOf("p9")).size)
        c.setStatus("tests", "t9", "retired")
        val deleted = c.request("/admin/api/listening/tests/t9") { method = HttpMethod.Delete; header("X-Confirm-Delete", "t9") }.status
        assertEquals(HttpStatusCode.OK, deleted, "a retired test goes, with the attempts stored before attempts were switched off")
        assertEquals(HttpStatusCode.OK, c.setStatus("passages", "p9", "retired").status)
        val gone = c.request("/admin/api/listening/passages/p9") { method = HttpMethod.Delete; header("X-Confirm-Delete", "p9") }
        assertEquals(HttpStatusCode.OK, gone.status, gone.bodyAsText())
        assertTrue(w.listening.answeredQuestions(listOf("p9-1", "p9-2")).isEmpty() && w.listening.passage("p9") == null)
    }

    @Test
    fun testsAreCheckedAndCannotPublishDraftRecordings() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1)))
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson(parts = """[{"passageId":"missing","title":"P"}]""")).status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson(parts = "[]")).status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson().replace("\"mini\"", "\"huge\"")).status)
        assertEquals(HttpStatusCode.Created, c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson()).status)
        assertEquals("draft", w.listening.test("t9")!!.status)
        assertEquals(HttpStatusCode.Conflict, c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson()).status, "same id again")
        assertEquals(HttpStatusCode.Conflict, c.setStatus("tests", "t9", "published").status, "the recording is still a draft")
        assertEquals(HttpStatusCode.OK, c.setStatus("passages", "p9", "published").status)
        assertEquals(HttpStatusCode.OK, c.setStatus("tests", "t9", "published").status)
        assertEquals(HttpStatusCode.OK, c.sendJson(HttpMethod.Put, "/admin/api/listening/tests/t9", testJson(title = "Renamed")).status)
        assertEquals("Renamed", w.listening.test("t9")!!.title)
        assertEquals("published", w.listening.test("t9")!!.status, "editing keeps the status")
    }

    @Test
    fun deletingNeedsTheIdSentAgainAndRespectsWhatUsesIt() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1)))
        c.sendJson(HttpMethod.Post, "/admin/api/listening/tests", testJson())
        suspend fun delete(kind: String, id: String, confirm: String? = id) =
            c.request("/admin/api/listening/$kind/$id") { method = HttpMethod.Delete; confirm?.let { header("X-Confirm-Delete", it) } }.status
        assertEquals(HttpStatusCode.PreconditionFailed, delete("passages", "p9", confirm = null))
        assertEquals(HttpStatusCode.Conflict, delete("passages", "p9"), "a test still uses it")
        assertEquals(listOf("t9"), json.parseToJsonElement(c.get("/admin/api/listening/passages").bodyAsText()).jsonArray[0].jsonObject["usedBy"]!!.jsonArray.map { it.jsonPrimitive.content })
        c.setStatus("passages", "p9", "published"); c.setStatus("tests", "t9", "published")
        assertEquals(HttpStatusCode.Conflict, delete("tests", "t9"), "retire a published test first")
        c.setStatus("tests", "t9", "retired")
        assertEquals(HttpStatusCode.OK, delete("tests", "t9"))
        assertEquals(HttpStatusCode.Conflict, delete("passages", "p9"), "retire a published recording first")
        c.setStatus("passages", "p9", "retired")
        assertEquals(HttpStatusCode.OK, delete("passages", "p9"))
        assertTrue(w.listening.passage("p9") == null && w.listening.question("p9-1") == null)
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") }, "the audio file is removed too")
    }

    @Test
    fun filesNoRecordingUsesAreListedAndDeleted() = testApplication {
        val w = world(importToken = tokenFor()); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/listening/unused-files").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.delete("/admin/api/listening/unused-files") { header("X-Examelon-Admin", "1") }.status)
        val script = createClient { }
        assertEquals(HttpStatusCode.Unauthorized, script.delete("/admin/api/listening/unused-files") { header(HttpHeaders.Authorization, "Bearer $importSecret"); header("X-Examelon-Admin", "1") }.status,
            "the import token cannot delete files")
        val c = browser(); c.signInAsAdmin(w)
        c.savePassage(HttpMethod.Post, "/admin/api/listening/passages", passageJson(), mapOf("n.m4a" to m4a(1)))
        val used = w.store.objects.keys.single { it.startsWith("listening/audio/p9-") }
        val old = java.time.Instant.now().minus(java.time.Duration.ofDays(3))
        fun file(key: String, age: java.time.Instant) {
            w.store.put(ObjectUpload(key, ByteArray(10), "audio/mp4", "x")); w.store.written[key] = age
        }
        file("listening/audio/det-sc-library-1a2b3c4d.m4a", old)
        file("listening/images/det-ph-harbour-town-1a2b3c4d.jpg", old)
        file("listening/audio/just-uploaded-1a2b3c4d.m4a", java.time.Instant.now())
        file("listen-repeat/audio/someone-else.mp3", old)
        w.store.written[used] = old

        val listed = json.parseToJsonElement(c.get("/admin/api/listening/unused-files").bodyAsText()).jsonObject
        assertEquals(listOf("listening/audio/det-sc-library-1a2b3c4d.m4a", "listening/images/det-ph-harbour-town-1a2b3c4d.jpg"),
            listed["files"]!!.jsonArray.map { it.jsonObject["key"]!!.jsonPrimitive.content }, "not a used file, a new upload or another feature's file")
        assertEquals(20L, listed["bytes"]!!.jsonPrimitive.long)

        val res = c.delete("/admin/api/listening/unused-files") { header("X-Examelon-Admin", "1") }
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        assertEquals("""{"deleted":2,"failed":0,"bytes":20}""", res.bodyAsText())
        assertEquals(setOf(used, "listening/audio/just-uploaded-1a2b3c4d.m4a"), w.store.objects.keys.filter { it.startsWith("listening/") }.toSet())
        assertTrue(w.store.objects.containsKey("listen-repeat/audio/someone-else.mp3"), "other features' files stay")
        assertTrue(w.deps.audit.list(1, 20, null).items.any { it.action == "listening.files.delete_unused" && it.actor == ADMIN_EMAIL })
    }

    /** A browser sends `Origin` on its own PUT, PATCH and DELETE too; CORS must not turn the editor's writes into errors. */
    @Test
    fun theDashboardsOwnPutPatchAndDeleteReachTheirHandlers() = testApplication {
        val w = world()
        application { module(auth, w.catalog, null, w.deps, selfOrigin = "https://api.test", corsOrigins = null) }
        for ((method, path) in listOf(HttpMethod.Put to "tests/t1", HttpMethod.Patch to "tests/t1/status", HttpMethod.Delete to "tests/t1")) {
            val res = client.request("/admin/api/listening/$path") {
                this.method = method
                header(HttpHeaders.Origin, "https://api.test"); header(HttpHeaders.Host, "api.test"); header("X-Forwarded-Proto", "https"); header("X-Examelon-Admin", "1")
            }
            assertEquals(HttpStatusCode.Unauthorized, res.status, "$method with the dashboard's own origin")
        }
        val stranger = client.request("/admin/api/listening/tests/t1") { method = HttpMethod.Put; header(HttpHeaders.Origin, "https://evil.example"); header("X-Examelon-Admin", "1") }
        assertEquals(HttpStatusCode.Forbidden, stranger.status, "another site is still refused")
    }

    @Test
    fun editingTheTimeLimitOfAnImportedTestWorks() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.Created, c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1)), status = "published").status)
        // What the editor sends: every field, empty replay limit as null, the format version of the import.
        val body = """{"id":"t1","exam":"pte_academic","title":"Test","kind":"mini","timeLimitSec":420,"formatVersion":"2026-11",
            "parts":[{"passageId":"p1","title":"Part 1","instructions":"","replayLimit":null}]}"""
        val res = c.sendJson(HttpMethod.Put, "/admin/api/listening/tests/t1", body)
        assertEquals(HttpStatusCode.OK, res.status, res.bodyAsText())
        assertEquals(420, w.listening.test("t1")!!.timeLimitSec)
        val cleared = c.sendJson(HttpMethod.Put, "/admin/api/listening/tests/t1", body.replace("\"timeLimitSec\":420", "\"timeLimitSec\":null"))
        assertEquals(HttpStatusCode.OK, cleared.status, cleared.bodyAsText())
        assertEquals(null, w.listening.test("t1")!!.timeLimitSec)
        val tooShort = c.sendJson(HttpMethod.Put, "/admin/api/listening/tests/t1", body.replace("420", "10"))
        assertEquals(HttpStatusCode.BadRequest, tooShort.status)
        assertTrue("time limit" in tooShort.bodyAsText())
    }

    // ───────────── speaking prompts ─────────────

    private val readText = "The new library opens at nine every morning and closes at six in the evening"
    private fun promptJson(id: String = "read-1", task: String = "read_aloud", text: String = readText, response: Int = 45) =
        """{"id":"$id","task":"$task","title":"Library hours","text":"$text","level":"B1","exams":["pte_academic"],"prepSeconds":0,"responseSeconds":$response}"""

    @Test
    fun speakingContentNeedsAnAdminSession() = testApplication {
        val w = world(); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/speaking/prompts").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson()).status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.sendJson(HttpMethod.Post, "/admin/api/speaking/import", "{}").status)
        // A learner's own token is no key to the dashboard.
        val learner = createClient { defaultRequest { header("X-Examelon-Admin", "1") } }
        assertEquals(HttpStatusCode.Unauthorized, learner.get("/admin/api/speaking/prompts") { header(HttpHeaders.Authorization, "Bearer ${learnerToken()}") }.status)
        assertTrue(w.speaking.allPrompts().isEmpty())
    }

    @Test
    fun anAdminCreatesEditsPublishesAndDeletesAPrompt() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertTrue(c.get("/admin/api/features").bodyAsText().contains("\"speaking\""), "a card on the Features hub")

        val created = c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson())
        assertEquals(HttpStatusCode.Created, created.status, created.bodyAsText())
        assertEquals("draft", w.speaking.prompt("read-1")!!.status)
        assertEquals(HttpStatusCode.Conflict, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson()).status, "the id is taken")

        val edited = c.sendJson(HttpMethod.Put, "/admin/api/speaking/prompts/read-1", promptJson().replace("Library hours", "Opening times"))
        assertEquals(HttpStatusCode.OK, edited.status, edited.bodyAsText())
        assertEquals("Opening times", w.speaking.prompt("read-1")!!.title)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/speaking/prompts/other", promptJson()).status, "the body's id must match the address")

        val published = c.sendJson(HttpMethod.Patch, "/admin/api/speaking/prompts/read-1/status", """{"status":"published"}""")
        assertEquals(HttpStatusCode.OK, published.status, published.bodyAsText())
        assertEquals("published", w.speaking.prompt("read-1")!!.status)

        // Published content cannot be deleted; retire first, and the id must be typed back.
        assertEquals(HttpStatusCode.Conflict, c.delete("/admin/api/speaking/prompts/read-1") { header("X-Confirm-Delete", "read-1") }.status)
        assertEquals(HttpStatusCode.OK, c.sendJson(HttpMethod.Patch, "/admin/api/speaking/prompts/read-1/status", """{"status":"retired"}""").status)
        assertEquals(HttpStatusCode.PreconditionFailed, c.delete("/admin/api/speaking/prompts/read-1").status)
        assertEquals(HttpStatusCode.OK, c.delete("/admin/api/speaking/prompts/read-1") { header("X-Confirm-Delete", "read-1") }.status)
        assertEquals(null, w.speaking.prompt("read-1"))

        val actions = w.deps.audit.list(1, 20, null).items.map { it.action }
        for (a in listOf("speaking.prompt.create", "speaking.prompt.edit", "speaking.prompt.status", "speaking.prompt.delete")) assertTrue(a in actions, "audit has $a")
    }

    @Test
    fun theEditorCannotSaveWhatTheImportRefuses() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val tooShort = c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson(text = "Too few words here"))
        assertEquals(HttpStatusCode.BadRequest, tooShort.status)
        assertTrue("words" in tooShort.bodyAsText())
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson(id = "Bad_ID")).status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson(task = "essay")).status)
        val thirtyWords = (1..30).joinToString(" ") { "word$it" }
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson(text = thirtyWords, response = 12)).status, "not enough time to read the text")
        val bundle = """{"prompts":[${promptJson(text = "Too few words here")}]}"""
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/import", bundle).status)
        assertTrue(w.speaking.allPrompts().isEmpty())
    }

    @Test
    fun importingABundleIsAllOrNothingAndIdempotent() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val good = promptJson("read-1")
        val topic = promptJson("topic-1", "speak_topic", "Describe a place where you like to spend your free time and explain why.", 45)
        // One bad prompt in the bundle: nothing is stored.
        val bad = c.sendJson(HttpMethod.Post, "/admin/api/speaking/import", """{"prompts":[$good,${promptJson("topic-2", "speak_topic", "short")}]}""")
        assertEquals(HttpStatusCode.BadRequest, bad.status)
        assertTrue(w.speaking.allPrompts().isEmpty())

        val first = c.sendJson(HttpMethod.Post, "/admin/api/speaking/import", """{"prompts":[$good,$topic]}""")
        assertEquals(HttpStatusCode.Created, first.status, first.bodyAsText())
        assertEquals(setOf("draft"), w.speaking.allPrompts().map { it.status }.toSet(), "imported content starts as a draft")
        w.speaking.setStatus("read-1", "published")
        val again = c.sendJson(HttpMethod.Post, "/admin/api/speaking/import", """{"prompts":[${good.replace("Library hours", "New title")},$topic]}""")
        assertEquals(HttpStatusCode.Created, again.status)
        assertTrue(again.bodyAsText().contains("\"updated\":2"))
        assertEquals(2, w.speaking.allPrompts().size)
        assertEquals("New title", w.speaking.prompt("read-1")!!.title)
        assertEquals("published", w.speaking.prompt("read-1")!!.status, "importing again keeps the status")
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/import", "not json").status)
    }

    @Test
    fun manyPromptsCanBePublishedAtOnceAllOrNothing() = testApplication {
        val w = world(importToken = tokenFor()); start(w)
        val c = browser(); c.signInAsAdmin(w)
        val ids = (1..5).map { "read-$it" }
        c.sendJson(HttpMethod.Post, "/admin/api/speaking/import", """{"prompts":[${ids.joinToString(",") { promptJson(it) }}]}""")

        val missing = c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":["read-1","nope"],"status":"published"}""")
        assertEquals(HttpStatusCode.BadRequest, missing.status)
        assertEquals(setOf("draft"), w.speaking.allPrompts().map { it.status }.toSet(), "nothing changed")
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":[],"status":"published"}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":["read-1"],"status":"live"}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":["Bad Id"],"status":"published"}""").status)

        val done = c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":${ids.joinToString(",", "[", "]") { "\"$it\"" }},"status":"published"}""")
        assertEquals(HttpStatusCode.OK, done.status, done.bodyAsText())
        assertTrue(done.bodyAsText().contains("\"changed\":5"))
        assertEquals(setOf("published"), w.speaking.allPrompts().map { it.status }.toSet())
        assertTrue(w.deps.audit.list(1, 20, null).items.any { it.action == "speaking.prompt.status_bulk" })

        // The import token may do it too, and nothing else on the dashboard.
        val script = createClient { }
        val viaToken = script.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":["read-1"],"status":"retired"}""") { header(HttpHeaders.Authorization, "Bearer $importSecret") }
        assertEquals(HttpStatusCode.OK, viaToken.status)
        assertEquals(HttpStatusCode.Unauthorized, createClient { defaultRequest { header("X-Examelon-Admin", "1") } }.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts/status", """{"ids":["read-1"],"status":"retired"}""").status)
    }

    @Test
    fun aPromptLearnersHaveAnsweredCannotBeDeleted() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        c.sendJson(HttpMethod.Post, "/admin/api/speaking/prompts", promptJson())
        w.speaking.saveAttempt(
            "learner-1",
            app.examelon.shared.api.SpeakingFeedback("a1", "read-1", app.examelon.shared.api.SpeakingTask.READ_ALOUD, "text", 80, "C1", emptyList(), app.examelon.shared.api.SpeechStats(4000, 0, 0), 5, 100),
            Instant.now(),
        )
        val refused = c.delete("/admin/api/speaking/prompts/read-1") { header("X-Confirm-Delete", "read-1") }
        assertEquals(HttpStatusCode.Conflict, refused.status)
        assertTrue("Retire" in refused.bodyAsText())
        assertTrue(c.get("/admin/api/speaking/prompts").bodyAsText().contains("\"attempts\":1"))
    }

    @Test
    fun theImportTokenCanLoadSpeakingContent() = testApplication {
        val w = world(importToken = tokenFor()); start(w)
        val c = createClient { }
        val res = c.sendJson(HttpMethod.Post, "/admin/api/speaking/import?status=published", """{"prompts":[${promptJson()}]}""") { header(HttpHeaders.Authorization, "Bearer $importSecret") }
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        assertEquals("published", w.speaking.prompt("read-1")!!.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/speaking/prompts") { header(HttpHeaders.Authorization, "Bearer $importSecret") }.status, "only to load content")
    }

    private val importSecret = "x".repeat(48)
    private fun sha256(text: String) = java.security.MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }
    private fun tokenFor(secret: String = importSecret, expires: String? = null) = ImportToken.parse(sha256(secret), expires)

    @Test
    fun theImportTokenLoadsListeningContentAndNothingElse() = testApplication {
        val w = world(importToken = tokenFor()); start(w)
        val c = createClient { }
        val res = c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1)), status = "published") { header(HttpHeaders.Authorization, "Bearer $importSecret") }
        assertEquals(HttpStatusCode.Created, res.status, res.bodyAsText())
        assertEquals("published", w.listening.passage("p1")!!.status)
        assertTrue(w.deps.audit.list(1, 10, null).items.any { it.actor == ImportToken.ACTOR && it.action.startsWith("listening") })
        // Not a key to the rest of the dashboard.
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/features") { header(HttpHeaders.Authorization, "Bearer $importSecret") }.status)
        assertEquals(HttpStatusCode.Unauthorized, c.get("/admin/api/audit") { header(HttpHeaders.Authorization, "Bearer $importSecret") }.status)
    }

    @Test
    fun aWrongOrExpiredImportTokenIsRefusedAndRepeatedGuessesAreStopped() = testApplication {
        val w = world(importToken = tokenFor(expires = "2020-01-01")); start(w)
        val c = createClient { }
        suspend fun attempt(secret: String) = c.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1))) { header(HttpHeaders.Authorization, "Bearer $secret") }.status
        assertEquals(HttpStatusCode.Unauthorized, attempt(importSecret), "expired")
        assertEquals(HttpStatusCode.Unauthorized, attempt("y".repeat(48)))
        assertEquals(HttpStatusCode.Unauthorized, attempt("short"))
        repeat(3) { attempt("z".repeat(48)) }
        assertEquals(HttpStatusCode.TooManyRequests, attempt(importSecret))
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") })
    }

    @Test
    fun withoutTheSettingABearerTokenOpensNothing() = testApplication {
        val w = world(); start(w)
        val res = createClient { }.importBundle(bundleJson(), mapOf("a.m4a" to m4a(1))) { header(HttpHeaders.Authorization, "Bearer $importSecret") }
        assertTrue(res.status == HttpStatusCode.Unauthorized || res.status == HttpStatusCode.Forbidden, "was ${res.status}")
        assertTrue(w.store.objects.keys.none { it.startsWith("listening/") })
    }

    @Test
    fun importTokenSettingsMustBeWellFormed() {
        assertEquals(null, ImportToken.parse(null, null))
        assertEquals(null, ImportToken.parse("not-a-hash", null))
        assertEquals(null, ImportToken.parse(sha256("a"), "next tuesday"))
        assertTrue(ImportToken.parse(sha256("a"), null)!!.expiresAt.isAfter(java.time.Instant.now().plusSeconds(29L * 24 * 3600)))
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.takeLast(32).toByteArray() else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }

    private val someone = "3f2b8c1e-0000-4000-8000-000000000001"

    /** The accounts Supabase would list; [broken] makes the read fail as a database error would. */
    class FakeAccounts(var broken: Boolean = false) : app.examelon.server.domain.plan.AccountDirectory {
        val all = mutableListOf<app.examelon.server.domain.plan.AccountInfo>()
        override fun findByEmail(email: String) = all.firstOrNull { it.email.equals(email, true) }?.let { app.examelon.server.domain.plan.AccountRef(it.id, it.email) }
        override fun emailsOf(ids: Collection<String>) = all.filter { it.id in ids }.associate { it.id to it.email }
        override fun list(query: String, limit: Int, offset: Int): app.examelon.server.domain.plan.AccountPage {
            if (broken) throw app.examelon.server.domain.plan.AccountsUnavailable("The list of learners could not be read from the database.")
            val found = all.filter { it.email.lowercase().contains(query.lowercase()) }.sortedByDescending { it.createdAt }
            return app.examelon.server.domain.plan.AccountPage(found.size, found.drop(offset).take(limit))
        }
        override fun find(id: String) = all.firstOrNull { it.id == id }
    }

    /** Changes the fake account list the way the database adapter changes Supabase's. */
    class FakeAccountAdmin(private val accounts: FakeAccounts) : app.examelon.server.domain.users.AccountAdmin {
        val deleted = mutableListOf<String>()
        override fun setSuspended(id: String, suspended: Boolean): Boolean {
            val i = accounts.all.indexOfFirst { it.id == id }
            if (i < 0) return false
            accounts.all[i] = accounts.all[i].copy(suspended = suspended)
            return true
        }
        override fun delete(id: String): Boolean { deleted += id; return accounts.all.removeAll { it.id == id } }
    }

    private fun account(n: Int, email: String) = app.examelon.server.domain.plan.AccountInfo("3f2b8c1e-0000-4000-8000-0000000000%02x".format(n), email, "2026-12-0${n}T10:00:00Z", null)

    @Test
    fun theUsersPageNeedsAnAdminSession() = testApplication {
        val w = world(); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/users").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/users/$someone").status)
        val learner = createClient { defaultRequest { header("X-Examelon-Admin", "1") } }
        assertEquals(HttpStatusCode.Unauthorized, learner.get("/admin/api/users") { header(HttpHeaders.Authorization, "Bearer ${learnerToken()}") }.status)
    }

    @Test
    fun anAdminListsSearchesAndOpensLearnersWithTheirPlanLevelAndTests() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        w.accounts.all += listOf(account(1, "ana@example.com"), account(2, "bia@example.com"), account(3, "caio@other.org"))
        val ana = w.accounts.all[0].id
        w.profiles.save(ana, app.examelon.shared.api.ProfileRequest("pt", listOf("exam"), "ielts_academic", 30, "Ana Souza", 1998, "BR"))
        w.plans.save(app.examelon.server.domain.plan.StoredSubscription(ana, "premium", "admin", "active", null, "gift", Instant.now()))
        val skills = listOf(app.examelon.shared.api.SkillLevel("speaking", "B1", 41))
        val overall = app.examelon.shared.api.SkillLevel("overall", "B1", 41)
        w.results.saveResult(ana, app.examelon.shared.api.TestResult("t1", "placement", "2026-12-12T10:00:00Z", overall, skills, 600), Instant.parse("2026-12-12T10:00:00Z"))
        w.results.saveSnapshot(ana, "s1", app.examelon.shared.api.LevelSnapshot("2026-12-12T10:00:00Z", overall, skills), Instant.parse("2026-12-12T10:00:00Z"))

        val all = json.parseToJsonElement(c.get("/admin/api/users").bodyAsText()).jsonObject
        assertEquals(3, all["total"]!!.jsonPrimitive.int)
        val first = all["users"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("caio@other.org", "bia@example.com", "ana@example.com"), first.map { it["email"]!!.jsonPrimitive.content }, "newest sign-up first")
        val row = first.last()
        assertEquals("Ana Souza", row["name"]!!.jsonPrimitive.content)
        assertEquals("premium", row["plan"]!!.jsonPrimitive.content)
        assertEquals("B1", row["level"]!!.jsonPrimitive.content)
        assertEquals(1, row["tests"]!!.jsonPrimitive.int)
        assertEquals("free", first.first()["plan"]!!.jsonPrimitive.content)

        val found = json.parseToJsonElement(c.get("/admin/api/users?q=EXAMPLE&pageSize=1&page=2").bodyAsText()).jsonObject
        assertEquals(2, found["total"]!!.jsonPrimitive.int)
        assertEquals(listOf("ana@example.com"), found["users"]!!.jsonArray.map { it.jsonObject["email"]!!.jsonPrimitive.content })

        val detail = json.parseToJsonElement(c.get("/admin/api/users/$ana").bodyAsText()).jsonObject
        assertEquals("ana@example.com", detail["email"]!!.jsonPrimitive.content)
        assertEquals("BR", detail["profile"]!!.jsonObject["country"]!!.jsonPrimitive.content)
        assertEquals("premium", detail["plan"]!!.jsonObject["plan"]!!.jsonPrimitive.content)
        assertEquals("t1", detail["tests"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
        assertTrue(c.get("/admin/api/audit").bodyAsText().contains("user.view"), "opening a learner is audited")
        // a learner who has not answered the questions has no profile
        val bia = json.parseToJsonElement(c.get("/admin/api/users/${w.accounts.all[1].id}").bodyAsText()).jsonObject
        assertEquals(kotlinx.serialization.json.JsonNull, bia["profile"])
    }

    @Test
    fun suspendingAndDeletingNeedAnAdminSession() = testApplication {
        val w = world(); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.sendJson(HttpMethod.Put, "/admin/api/users/$someone/suspended", """{"suspended":true}""").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.sendJson(HttpMethod.Post, "/admin/api/users/$someone/delete", """{"confirmEmail":"x@y.z"}""").status)
        val learner = createClient { defaultRequest { header("X-Examelon-Admin", "1") } }
        val tried = learner.sendJson(HttpMethod.Post, "/admin/api/users/$someone/delete", """{"confirmEmail":"x@y.z"}""") { header(HttpHeaders.Authorization, "Bearer ${learnerToken()}") }
        assertEquals(HttpStatusCode.Unauthorized, tried.status, "a learner's own token is no key to the dashboard")
    }

    @Test
    fun anAdminSuspendsAndReactivatesALearnerAndItIsAudited() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        w.accounts.all += account(1, "ana@example.com")
        val ana = w.accounts.all[0].id
        val on = c.sendJson(HttpMethod.Put, "/admin/api/users/$ana/suspended", """{"suspended":true}""")
        assertEquals(HttpStatusCode.OK, on.status, on.bodyAsText())
        assertTrue(json.parseToJsonElement(on.bodyAsText()).jsonObject["suspended"]!!.jsonPrimitive.content.toBoolean())
        assertTrue(json.parseToJsonElement(c.get("/admin/api/users").bodyAsText()).jsonObject["users"]!!.jsonArray.single().jsonObject["suspended"]!!.jsonPrimitive.content.toBoolean())
        val off = c.sendJson(HttpMethod.Put, "/admin/api/users/$ana/suspended", """{"suspended":false}""")
        assertFalse(json.parseToJsonElement(off.bodyAsText()).jsonObject["suspended"]!!.jsonPrimitive.content.toBoolean())
        val audit = c.get("/admin/api/audit").bodyAsText()
        assertTrue(audit.contains("user.suspend") && audit.contains("user.unsuspend"))
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/users/$ana/suspended", "nonsense").status)
        assertEquals(HttpStatusCode.NotFound, c.sendJson(HttpMethod.Put, "/admin/api/users/3f2b8c1e-0000-4000-8000-0000000000ee/suspended", """{"suspended":true}""").status)
    }

    @Test
    fun anAdministratorAccountIsNeverSuspendedOrDeletedFromTheDashboard() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        w.accounts.all += app.examelon.server.domain.plan.AccountInfo("3f2b8c1e-0000-4000-8000-0000000000ff", ADMIN_EMAIL, null, null)
        val id = w.accounts.all[0].id
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/users/$id/suspended", """{"suspended":true}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/users/$id/delete", """{"confirmEmail":"$ADMIN_EMAIL"}""").status)
        assertEquals(1, w.accounts.all.size)
    }

    @Test
    fun deletingAnAccountNeedsTheEmailTypedAgainAndRefusesALearnerWhoPaysElsewhere() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        w.accounts.all += listOf(account(1, "ana@example.com"), account(2, "bia@example.com"))
        val ana = w.accounts.all[0].id
        val bia = w.accounts.all[1].id
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/users/$ana/delete", """{"confirmEmail":"bia@example.com"}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Post, "/admin/api/users/$ana/delete", "{}").status)
        assertEquals(2, w.accounts.all.size)
        // a learner who pays through a store must cancel there first
        w.plans.save(app.examelon.server.domain.plan.StoredSubscription(bia, "premium", "store", "active", null, null, Instant.now()))
        assertEquals(HttpStatusCode.Conflict, c.sendJson(HttpMethod.Post, "/admin/api/users/$bia/delete", """{"confirmEmail":"bia@example.com"}""").status)
        assertEquals(2, w.accounts.all.size)
        // the typed address is compared without regard to case and spaces
        val done = c.sendJson(HttpMethod.Post, "/admin/api/users/$ana/delete", """{"confirmEmail":"  ANA@example.com "}""")
        assertEquals(HttpStatusCode.NoContent, done.status, done.bodyAsText())
        assertEquals(listOf(bia), w.accounts.all.map { it.id })
        val audit = c.get("/admin/api/audit").bodyAsText()
        assertTrue(audit.contains("user.delete") && audit.contains(ana))
        assertFalse(audit.contains("ana@example.com"), "the e-mail leaves with the account")
        assertEquals(HttpStatusCode.NotFound, c.sendJson(HttpMethod.Post, "/admin/api/users/$ana/delete", """{"confirmEmail":"ana@example.com"}""").status)
    }

    @Test
    fun theUsersPageRefusesBadInputAndSaysWhenTheListCannotBeRead() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.BadRequest, c.get("/admin/api/users?q=${"x".repeat(101)}").status)
        assertEquals(HttpStatusCode.BadRequest, c.get("/admin/api/users/not-an-id").status)
        assertEquals(HttpStatusCode.NotFound, c.get("/admin/api/users/$someone").status)
        w.accounts.broken = true
        val down = c.get("/admin/api/users")
        assertEquals(HttpStatusCode.ServiceUnavailable, down.status)
        assertTrue(down.bodyAsText().contains("could not be read"), "never an empty list that looks like no users")
    }

    @Test
    fun plansNeedAnAdminSession() = testApplication {
        val w = world(); start(w)
        val anonymous = browser()
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/plans").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.get("/admin/api/plans/$someone").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.sendJson(HttpMethod.Put, "/admin/api/plans/$someone", "{}").status)
        assertEquals(HttpStatusCode.Unauthorized, anonymous.delete("/admin/api/plans/$someone").status)
        // A learner's own token is no key to the dashboard: a learner cannot make themselves premium.
        val learner = createClient { defaultRequest { header("X-Examelon-Admin", "1") } }
        val put = learner.sendJson(HttpMethod.Put, "/admin/api/plans/learner-1", "{}") { header(HttpHeaders.Authorization, "Bearer ${learnerToken()}") }
        assertEquals(HttpStatusCode.Unauthorized, put.status)
        assertEquals(0, w.plans.count())
    }

    @Test
    fun anAdminGrantsAndRemovesPremiumAndTheLearnerSeesIt() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertFalse(c.get("/admin/api/features").bodyAsText().contains("\"plans\""), "users have their own page, not a card on the Features hub")
        val learner = "3f2b8c1e-0000-4000-8000-0000000000aa"
        fun token() = sign(learner, "l@example.com", "aal1", "s")
        suspend fun plan() = json.parseToJsonElement(createClient {}.get("/v1/me/plan") { header(HttpHeaders.Authorization, "Bearer ${token()}") }.bodyAsText()).jsonObject["plan"]!!.jsonPrimitive.content

        assertEquals("free", plan())
        val granted = c.sendJson(HttpMethod.Put, "/admin/api/plans/$learner", """{"days":30,"note":"beta tester"}""")
        assertEquals(HttpStatusCode.OK, granted.status, granted.bodyAsText())
        assertEquals("premium", plan())
        assertEquals("beta tester", w.plans.subscription(learner)!!.note)
        assertTrue(c.get("/admin/api/audit").bodyAsText().contains("plan.grant"))

        assertEquals(HttpStatusCode.OK, c.delete("/admin/api/plans/$learner").status)
        assertEquals("free", plan())
        assertEquals(HttpStatusCode.NotFound, c.delete("/admin/api/plans/$learner").status, "nothing left to remove")
        assertTrue(c.get("/admin/api/audit").bodyAsText().contains("plan.revoke"))
    }

    @Test
    fun limitsNeedAnAdminSessionAndAnAdminSetsTheFreePlansLimits() = testApplication {
        val w = world(); start(w)
        assertEquals(HttpStatusCode.Unauthorized, browser().get("/admin/api/plans/limits").status)
        assertEquals(HttpStatusCode.Unauthorized, browser().sendJson(HttpMethod.Put, "/admin/api/plans/limits", """{"testsPerDay":5}""").status)
        val c = browser(); c.signInAsAdmin(w)
        // Nothing set yet: the defaults of the code.
        assertEquals("""{"testsPerDay":1,"practicePerDay":null,"placementTests":1}""", c.get("/admin/api/plans/limits").bodyAsText())
        val saved = c.sendJson(HttpMethod.Put, "/admin/api/plans/limits", """{"testsPerDay":3,"practicePerDay":50}""")
        assertEquals(HttpStatusCode.OK, saved.status, saved.bodyAsText())
        assertEquals(app.examelon.shared.api.PlanLimits(3, 50, null), w.plans.freeLimits())
        // A learner sees the new limits on their plan.
        val learner = "3f2b8c1e-0000-4000-8000-0000000000bb"
        val plan = json.decodeFromString<app.examelon.shared.api.PlanResponse>(
            createClient {}.get("/v1/me/plan") { header(HttpHeaders.Authorization, "Bearer ${sign(learner, "l@example.com", "aal1", "s")}") }.bodyAsText(),
        )
        assertEquals(app.examelon.shared.api.PlanLimits(3, 50, null), plan.limits)
        assertTrue(c.get("/admin/api/audit").bodyAsText().contains("plan.limits"))
    }

    @Test
    fun theLimitsAreChecked() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        for (body in listOf("""{"testsPerDay":-1}""", """{"practicePerDay":10001}""", "nonsense", """{"testsPerDay":"many"}""")) {
            assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/plans/limits", body).status, body)
        }
        assertNull(w.plans.freeLimits(), "a refused change stores nothing")
        assertEquals(HttpStatusCode.OK, c.sendJson(HttpMethod.Put, "/admin/api/plans/limits", """{"testsPerDay":0}""").status, "0 is allowed: none")
    }

    @Test
    fun grantingChecksTheUserIdTheDaysAndTheNote() = testApplication {
        val w = world(); start(w)
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/plans/not-a-user", "{}").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/plans/$someone", """{"days":0}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/plans/$someone", """{"days":99999}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/plans/$someone", """{"note":"${"x".repeat(201)}"}""").status)
        assertEquals(HttpStatusCode.BadRequest, c.sendJson(HttpMethod.Put, "/admin/api/plans/$someone", "nonsense").status)
        assertEquals(0, w.plans.count())
        assertEquals(HttpStatusCode.OK, c.sendJson(HttpMethod.Put, "/admin/api/plans/${someone.uppercase()}", "{}").status, "no days: no end")
        assertEquals(null, w.plans.subscription(someone)!!.currentPeriodEnd)
    }

    @Test
    fun aPlanFromAStoreIsNotChangedByHand() = testApplication {
        val w = world(); start(w)
        w.plans.save(app.examelon.server.domain.plan.StoredSubscription(someone, "premium", "store", "active", null, null, Instant.now()))
        val c = browser(); c.signInAsAdmin(w)
        assertEquals(HttpStatusCode.Conflict, c.sendJson(HttpMethod.Put, "/admin/api/plans/$someone", "{}").status)
        assertEquals(HttpStatusCode.Conflict, c.delete("/admin/api/plans/$someone").status)
        assertEquals("store", w.plans.subscription(someone)!!.source)
    }

    private fun <T> runBlocking(block: suspend () -> T): T = kotlinx.coroutines.runBlocking { block() }
}
