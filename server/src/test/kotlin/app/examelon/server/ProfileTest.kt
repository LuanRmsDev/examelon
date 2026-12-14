
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcProfileRepository
import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.plan.AccountDirectory
import app.examelon.server.domain.plan.AccountRef
import app.examelon.server.domain.plan.PlanAdmin
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.ProfileOptions
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class ProfileTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY)))
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val profiles = JdbcProfileRepository(db)
    private val plans = JdbcPlanRepository(db)
    private val user = "3f2b8c1e-0000-4000-8000-0000000000b1"
    private val answers = ProfileRequest("pt", listOf("exam", "study"), "ielts_academic", 30, "  Ana Souza ", 1998, "BR")

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    private fun app(block: suspend io.ktor.server.testing.ApplicationTestBuilder.() -> Unit) = testApplication {
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), profiles = profiles, plans = plans) }
        block()
    }

    private suspend fun io.ktor.server.testing.ApplicationTestBuilder.save(body: String, who: String = user) =
        client.put("/v1/me/profile") { bearerAuth(token(who)); header(HttpHeaders.ContentType, ContentType.Application.Json.toString()); setBody(body) }

    private fun body(p: ProfileRequest = answers) = json.encodeToString(ProfileRequest.serializer(), p)

    @Test
    fun theProfileNeedsASignedInLearner() = app {
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me/profile").status)
        assertEquals(HttpStatusCode.Unauthorized, client.put("/v1/me/profile") { setBody(body()) }.status)
    }

    @Test
    fun aNewLearnerHasNotAnsweredYet() = app {
        val r = client.get("/v1/me/profile") { bearerAuth(token(user)) }
        assertEquals(HttpStatusCode.OK, r.status)
        assertEquals("private, no-store", r.headers[HttpHeaders.CacheControl])
        assertFalse(json.decodeFromString<ProfileResponse>(r.bodyAsText()).completed)
    }

    @Test
    fun theAnswersAreSavedAndComeBack() = app {
        assertEquals(HttpStatusCode.OK, save(body()).status)
        val p = json.decodeFromString<ProfileResponse>(client.get("/v1/me/profile") { bearerAuth(token(user)) }.bodyAsText())
        assertTrue(p.completed)
        assertEquals("pt", p.nativeLanguage)
        assertEquals(listOf("exam", "study"), p.goals)
        assertEquals("ielts_academic", p.targetExam)
        assertEquals(30, p.dailyMinutes)
        assertEquals("Ana Souza", p.displayName)
        assertEquals(1998, p.birthYear)
        assertEquals("BR", p.country)
        // answering again replaces, it does not add a second row
        save(body(answers.copy(targetExam = ProfileOptions.NO_EXAM, goals = listOf("improve"))))
        val again = json.decodeFromString<ProfileResponse>(client.get("/v1/me/profile") { bearerAuth(token(user)) }.bodyAsText())
        assertEquals("none", again.targetExam)
        assertEquals(listOf("improve"), again.goals)
    }

    @Test
    fun oneLearnerNeverSeesAnothersAnswers() = app {
        save(body())
        val other = json.decodeFromString<ProfileResponse>(client.get("/v1/me/profile") { bearerAuth(token("3f2b8c1e-0000-4000-8000-0000000000b2")) }.bodyAsText())
        assertFalse(other.completed)
    }

    @Test
    fun theNameAndTheYearOfBirthStayAsFirstGiven() = app {
        save(body())
        assertEquals(HttpStatusCode.OK, save(body(answers.copy(displayName = "Someone Else", birthYear = 1980, country = "PT", dailyMinutes = 60))).status)
        val p = json.decodeFromString<ProfileResponse>(client.get("/v1/me/profile") { bearerAuth(token(user)) }.bodyAsText())
        assertEquals("Ana Souza", p.displayName)
        assertEquals(1998, p.birthYear)
        // the other answers do change
        assertEquals("PT", p.country)
        assertEquals(60, p.dailyMinutes)
    }

    @Test
    fun anythingOutsideTheListsIsRefused() = app {
        val bad = listOf(
            answers.copy(nativeLanguage = "klingon"), answers.copy(goals = emptyList()), answers.copy(goals = listOf("exam", "study", "work", "job")),
            answers.copy(goals = listOf("exam", "exam")), answers.copy(goals = listOf("world-domination")), answers.copy(targetExam = "gre"),
            answers.copy(dailyMinutes = 7), answers.copy(birthYear = 0), answers.copy(birthYear = 1850), answers.copy(birthYear = java.time.Year.now().value - 12),
            answers.copy(country = "ZZ"), answers.copy(displayName = "x".repeat(61)), answers.copy(displayName = "bad\nname"),
        )
        for (p in bad) assertEquals(HttpStatusCode.BadRequest, save(body(p)).status, p.toString())
        assertEquals(HttpStatusCode.BadRequest, save("nope").status)
        assertFalse(json.decodeFromString<ProfileResponse>(client.get("/v1/me/profile") { bearerAuth(token(user)) }.bodyAsText()).completed)
    }

    @Test
    fun theNameAndTheCountryAreOptionalButTheYearOfBirthIsNot() = app {
        val minimal = answers.copy(displayName = "   ", country = null)
        assertEquals(HttpStatusCode.OK, save(body(minimal)).status)
        val p = json.decodeFromString<ProfileResponse>(client.get("/v1/me/profile") { bearerAuth(token(user)) }.bodyAsText())
        assertEquals(null, p.displayName)
        assertEquals(null, p.country)
        // thirteen is old enough, twelve is not
        assertEquals(HttpStatusCode.OK, save(body(answers.copy(birthYear = java.time.Year.now().value - 13))).status)
        assertEquals(HttpStatusCode.BadRequest, save(body(answers.copy(birthYear = java.time.Year.now().value - 12))).status)
    }

    @Test
    fun everyListedExamIsOneTheAppHasLabelsFor() {
        assertTrue(ProfileOptions.exams.all { it.label.isNotBlank() })
        assertEquals(ProfileOptions.exams.size, ProfileOptions.exams.map { it.code }.distinct().size)
    }

    // ---- finding a learner by e-mail in the dashboard ----

    private class Directory(vararg accounts: AccountRef) : AccountDirectory {
        private val all = accounts.toList()
        override fun findByEmail(email: String) = all.firstOrNull { it.email.equals(email, ignoreCase = true) }
        override fun emailsOf(ids: Collection<String>) = all.filter { it.id in ids }.associate { it.id to it.email }
    }

    private class Audit : AuditLog {
        val entries = mutableListOf<String>()
        override fun record(actor: String, action: String, target: String?, detail: String?, ip: String?) { entries += "$actor $action $target" }
        override fun list(page: Int, pageSize: Int, action: String?) = error("not used")
    }

    private val admin = PlanAdmin(plans, Audit(), Directory(AccountRef(user, "Ana@Example.com")))

    @Test
    fun anAdministratorFindsALearnerByEmailWhateverTheCase() {
        val found = admin.lookupByEmail("  ana@example.COM ")
        assertEquals(user, found.userId)
        assertEquals("Ana@Example.com", found.email)
        assertEquals("free", found.plan)
    }

    @Test
    fun anUnknownOrMalformedEmailIsRefused() {
        assertEquals(404, assertFailsWith<AdminException> { admin.lookupByEmail("nobody@example.com") }.status)
        for (bad in listOf("", "no-at-sign", "a b@example.com", "x".repeat(250) + "@e.com")) assertEquals(400, assertFailsWith<AdminException>(bad) { admin.lookupByEmail(bad) }.status)
    }

    @Test
    fun premiumGivenToAFoundLearnerShowsTheEmailEverywhere() {
        val id = admin.lookupByEmail("ana@example.com").userId
        admin.grant("boss@examelon.app", null, id, 30, "gift")
        assertEquals("premium", admin.lookupByEmail("ana@example.com").plan)
        assertEquals("Ana@Example.com", admin.overview().recent.single().email)
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
