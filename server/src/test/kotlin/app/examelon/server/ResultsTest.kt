
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.platform.SupabaseAuthConfig
import app.examelon.shared.api.PlanResponse
import app.examelon.shared.api.ProgressResponse
import app.examelon.shared.api.TestKinds
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.Evidence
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
import java.time.Instant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class ResultsTest {
    private val keyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val publicKey = keyPair.public as ECPublicKey
    private val privateKey = keyPair.private as ECPrivateKey
    private val issuer = "https://test-project.supabase.co/auth/v1"
    private val jwkProvider = JwkProvider {
        Jwk.fromValues(mapOf("kid" to "k", "kty" to "EC", "alg" to "ES256", "use" to "sig", "crv" to "P-256", "x" to b64(publicKey.w.affineX), "y" to b64(publicKey.w.affineY)))
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val repository = JdbcResultsRepository(db)

    private var clock = Instant.parse("2026-12-12T12:00:00Z")
    private var ids = 0
    private val service = ResultsService(repository, now = { clock }, newId = { "id-${ids++}" })

    private fun token(subject: String): String = JWT.create()
        .withKeyId("k").withIssuer(issuer).withAudience("authenticated").withSubject(subject)
        .withExpiresAt(Instant.now().plusSeconds(3600)).sign(Algorithm.ECDSA256(publicKey, privateKey))

    /** Evidence for a ladder test: [passed] levels mastered from A2 up. */
    private fun ladder(vararg passed: Pair<String, Int>): Map<String, List<Evidence>> = passed.associate { (skill, n) ->
        skill to listOf(Cefr.A2, Cefr.B1, Cefr.B2, Cefr.C1).mapIndexed { i, level -> Evidence(level, if (i < n) 3.0 else 0.0, 3.0) }
    }

    @Test
    fun theFirstTestSetsTheLevelAndWritesOneSnapshot() {
        val result = service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 3, "grammar" to 2, "listening" to 3), 600)!!
        assertEquals("B2", result.skills.single { it.skill == "reading" }.cefr)
        assertEquals("B1", result.skills.single { it.skill == "grammar" }.cefr)
        assertEquals("B2", result.overall.cefr, "overall averages the core skills; grammar is not in it")
        val progress = service.progress("u1")
        assertEquals(1, progress.history.size)
        assertEquals("B2", progress.current!!.overall.cefr)
        assertEquals(1, progress.placementsTaken)
        assertEquals(600, progress.results.single().durationSec)
    }

    @Test
    fun aMockTestKeepsItsExamAndItsScoreOnTheExamsScale() {
        service.record("u1", TestKinds.MOCK, ladder("reading" to 3), 0, exam = "toefl_ibt", examScore = { "4.5" })
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 3), 0)
        val results = service.progress("u1").results
        assertEquals("toefl_ibt" to "4.5", results.single { it.kind == TestKinds.MOCK }.let { it.exam to it.examScore })
        assertEquals(null to null, results.single { it.kind == TestKinds.PLACEMENT }.let { it.exam to it.examScore })
    }

    private fun level(skill: String = "reading") = service.progress("u1").current!!.skills.single { it.skill == skill }.cefr

    @Test
    fun theLevelIsTheAverageOfTheLastPlacementTestAndTheLastTestOfEachExam() {
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 1), 0) // A2
        assertEquals("A2", level())
        clock = clock.plusSeconds(60)
        service.record("u1", TestKinds.MOCK, ladder("reading" to 4), 0, exam = "toefl_ibt") // C1
        val two = service.progress("u1").current!!.skills.single { it.skill == "reading" }
        assertTrue(two.cefr in setOf("B1", "B2"), "a placement at A2 and a TOEFL test at C1 average in between: ${two.cefr}")
        clock = clock.plusSeconds(60)
        service.record("u1", TestKinds.MOCK, ladder("reading" to 4), 0, exam = "ielts_academic") // C1
        val three = service.progress("u1").current!!.skills.single { it.skill == "reading" }
        assertTrue(three.score > two.score, "a second exam at C1 raises the average")
        assertEquals(3, service.progress("u1").results.size)
    }

    @Test
    fun anOlderSittingOfTheSameTestNoLongerCounts() {
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 1), 0) // A2
        clock = clock.plusSeconds(60)
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 4), 0) // C1, replaces the first
        assertEquals("C1", level(), "only the newest placement test counts, so a big improvement shows at once")
        clock = clock.plusSeconds(60)
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 1), 0) // A2 again
        assertEquals("A2", level(), "and so does a drop")
        assertEquals(3, service.progress("u1").history.size)
    }

    @Test
    fun anExamThatCannotReportEveryLevelIsKeptButLeavesTheLevelAlone() {
        val partial = ResultsService(repository, now = { clock }, newId = { "id-${ids++}" }, countsTowardLevel = { it != "cambridge_c1_advanced" })
        partial.record("u1", TestKinds.PLACEMENT, ladder("reading" to 1), 0) // A2
        clock = clock.plusSeconds(60)
        val cambridge = partial.record("u1", TestKinds.MOCK, ladder("reading" to 4), 0, exam = "cambridge_c1_advanced", examScore = { "190" })
        assertEquals("C1", cambridge!!.skills.single().cefr, "the test's own result still shows")
        assertEquals("A2", level(), "but the level stays where the placement test put it")
        assertEquals(1, partial.progress("u1").history.size, "no new snapshot")
        assertEquals(2, partial.progress("u1").results.size, "and the test is listed")
        clock = clock.plusSeconds(60)
        partial.record("u1", TestKinds.MOCK, ladder("reading" to 4), 0, exam = "toefl_ibt") // C1, counts
        assertTrue(level() in setOf("B1", "B2"), "an exam that covers A1 to C2 still counts: the average of A2 and C1")
    }

    @Test
    fun aLearnerWhoTookOnlyAnExamThatDoesNotCountHasNoLevelYet() {
        val partial = ResultsService(repository, now = { clock }, countsTowardLevel = { false })
        assertNotNull(partial.record("u1", TestKinds.MOCK, ladder("reading" to 4), 0, exam = "cambridge_c1_advanced"))
        assertNull(partial.progress("u1").current)
    }

    @Test
    fun noNewSnapshotWhenNothingChanged() {
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 3), 0)
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 3), 0)
        assertEquals(1, service.progress("u1").history.size)
        assertEquals(2, service.progress("u1").results.size)
    }

    @Test
    fun aSkillTheNewTestDidNotMeasureKeepsItsLevel() {
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 3, "grammar" to 3), 0)
        clock = clock.plusSeconds(60)
        service.record("u1", TestKinds.MOCK, ladder("reading" to 3), 0)
        val grammar = service.progress("u1").current!!.skills.singleOrNull { it.skill == "grammar" }
        assertNotNull(grammar)
    }

    @Test
    fun anOldSpeakingLevelStopsCountingOnceFluencyAndPronunciationAreMeasured() {
        service.record("u", "placement", ladder("listening" to 2, "speaking" to 4), 600)
        assertTrue(service.progress("u").current!!.skills.any { it.skill == "speaking" })
        clock = clock.plusSeconds(60)
        service.record("u", "placement", ladder("listening" to 2, "fluency" to 2, "pronunciation" to 2), 600)
        val skills = service.progress("u").current!!.skills.map { it.skill }
        assertEquals(listOf("fluency", "listening", "pronunciation"), skills.sorted())
    }

    @Test
    fun nothingToMeasureSavesNothing() {
        assertNull(service.record("u1", TestKinds.PLACEMENT, emptyMap(), 0))
        assertNull(service.progress("u1").current)
        assertEquals(0, service.progress("u1").placementsTaken)
    }

    @Test
    fun learnersDoNotSeeEachOther() {
        service.record("u1", TestKinds.PLACEMENT, ladder("reading" to 3), 0)
        assertTrue(service.progress("u2").results.isEmpty())
        assertEquals(0, service.placementsTaken("u2"))
    }

    @Test
    fun theDatabaseRefusesAnUnknownKindOrLevel() {
        db.connection.use { c ->
            val bad = listOf(
                "INSERT INTO test_results VALUES ('a','u','exam',CURRENT_TIMESTAMP,'B1',50,'[]',0)",
                "INSERT INTO test_results VALUES ('b','u','mock',CURRENT_TIMESTAMP,'D9',50,'[]',0)",
                "INSERT INTO test_results VALUES ('c','u','mock',CURRENT_TIMESTAMP,'B1',500,'[]',0)",
                "INSERT INTO level_snapshots VALUES ('d','u',CURRENT_TIMESTAMP,'X1',50,'[]')",
            )
            for (sql in bad) kotlin.test.assertFailsWith<java.sql.SQLException>(sql) { c.createStatement().execute(sql) }
        }
    }

    @Test
    fun theProgressEndpointNeedsAnAccountReturnsOnlyOwnDataAndIsNotCached() = testApplication {
        service.record("alice", TestKinds.PLACEMENT, ladder("reading" to 3), 0)
        application {
            module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), results = repository)
        }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/me/progress").status)
        val alice = client.get("/v1/me/progress") { bearerAuth(token("alice")) }
        assertEquals(HttpStatusCode.OK, alice.status)
        assertEquals("private, no-store", alice.headers[HttpHeaders.CacheControl])
        assertEquals("B2", json.decodeFromString<ProgressResponse>(alice.bodyAsText()).current!!.overall.cefr)
        val bob = json.decodeFromString<ProgressResponse>(client.get("/v1/me/progress") { bearerAuth(token("bob")) }.bodyAsText())
        assertNull(bob.current)
        assertTrue(bob.results.isEmpty())
    }

    @Test
    fun thePlanSaysHowManyPlacementTestsWereTaken() = testApplication {
        service.record("alice", TestKinds.PLACEMENT, ladder("reading" to 3), 0)
        application { module(SupabaseAuthConfig(issuer = issuer, jwkProvider = jwkProvider), results = repository) }
        val alice = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token("alice")) }.bodyAsText())
        assertEquals(1, alice.placementsTaken)
        val bob = json.decodeFromString<PlanResponse>(client.get("/v1/me/plan") { bearerAuth(token("bob")) }.bodyAsText())
        assertEquals(0, bob.placementsTaken)
    }

    private fun b64(n: BigInteger): String {
        val bytes = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else it }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32 - bytes.size) + bytes)
    }
}
