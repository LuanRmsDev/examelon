
package app.examelon.server

import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcAccountAdmin
import app.examelon.server.data.jdbc.JdbcAccountDirectory
import app.examelon.server.data.jdbc.JdbcPlanRepository
import app.examelon.server.data.jdbc.JdbcProfileRepository
import app.examelon.server.data.jdbc.JdbcResultsRepository
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The adapter that suspends and deletes accounts, on H2 with a stand-in for Supabase's `auth` schema. */
class JdbcAccountAdminTest {
    private val db = Database.dataSource("jdbc:h2:mem:${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val ana = "3f2b8c1e-0000-4000-8000-0000000000a1"
    private val bia = "3f2b8c1e-0000-4000-8000-0000000000b2"
    private val admin = JdbcAccountAdmin(db)
    private val directory = JdbcAccountDirectory(db)

    init {
        db.connection.use { c ->
            c.createStatement().use { st ->
                st.execute("CREATE SCHEMA auth")
                st.execute("CREATE TABLE auth.users (id UUID PRIMARY KEY, email VARCHAR(255), created_at TIMESTAMP WITH TIME ZONE, last_sign_in_at TIMESTAMP WITH TIME ZONE, banned_until TIMESTAMP WITH TIME ZONE, deleted_at TIMESTAMP WITH TIME ZONE)")
                st.execute("CREATE TABLE auth.sessions (id UUID PRIMARY KEY, user_id UUID NOT NULL)")
                st.execute("INSERT INTO auth.users (id, email, created_at) VALUES ('$ana', 'ana@example.com', CURRENT_TIMESTAMP), ('$bia', 'bia@example.com', CURRENT_TIMESTAMP)")
                st.execute("INSERT INTO auth.sessions (id, user_id) VALUES ('${UUID.randomUUID()}', '$ana'), ('${UUID.randomUUID()}', '$bia')")
            }
        }
    }

    private fun sessions(user: String) = db.connection.use { c -> c.prepareStatement("SELECT count(*) FROM auth.sessions WHERE user_id = ?").use { st -> st.setObject(1, UUID.fromString(user)); st.executeQuery().use { rs -> rs.next(); rs.getInt(1) } } }

    @Test
    fun suspendingBlocksTheAccountAndEndsItsSessionsAndReactivatingLiftsIt() {
        assertFalse(directory.find(ana)!!.suspended)
        assertTrue(admin.setSuspended(ana, true))
        assertTrue(directory.find(ana)!!.suspended)
        assertEquals(0, sessions(ana))
        assertEquals(1, sessions(bia), "someone else keeps their session")
        assertFalse(directory.find(bia)!!.suspended)
        assertTrue(admin.setSuspended(ana, false))
        assertFalse(directory.find(ana)!!.suspended)
        assertFalse(admin.setSuspended("3f2b8c1e-0000-4000-8000-0000000000ee", true), "no such account")
    }

    @Test
    fun deletingRemovesTheAccountAndEverythingStoredAboutThemAndNobodyElses() {
        for (u in listOf(ana, bia)) {
            JdbcProfileRepository(db).save(u, ProfileRequest("pt", listOf("exam"), "ielts_academic", 30, "Name", 1998, "BR"))
            JdbcPlanRepository(db).save(StoredSubscription(u, "premium", "admin", "active", null, null, Instant.now()))
            val level = SkillLevel("overall", "B1", 40)
            JdbcResultsRepository(db).saveResult(u, TestResult("t-${u.takeLast(4)}", "placement", "2026-12-12T10:00:00Z", level, listOf(level)), Instant.parse("2026-12-12T10:00:00Z"))
        }
        assertTrue(admin.delete(ana))
        assertNull(directory.find(ana))
        assertNull(JdbcProfileRepository(db).find(ana))
        assertNull(JdbcPlanRepository(db).subscription(ana))
        assertEquals(0, JdbcResultsRepository(db).countResults(ana, "placement"))
        assertNotNull(directory.find(bia))
        assertNotNull(JdbcProfileRepository(db).find(bia))
        assertNotNull(JdbcPlanRepository(db).subscription(bia))
        assertEquals(1, JdbcResultsRepository(db).countResults(bia, "placement"))
        assertFalse(admin.delete(ana), "already gone")
    }

    @Test
    fun theDashboardDeletesExactlyWhatTheLearnerOwnDeleteFunctionDeletes() {
        // delete_own_account is the newest definition in the Postgres migrations; the two lists must never drift apart.
        val latest = File("data/src/main/resources/db/migration-postgres").listFiles { f -> f.extension == "sql" && "delete_own_account" in f.readText() }!!
            .maxBy { it.name.substringBefore("__").removePrefix("V").toInt() }
        val inFunction = Regex("DELETE FROM public\\.(\\w+) WHERE user_id").findAll(latest.readText()).map { it.groupValues[1] }.toSet()
        assertEquals(inFunction, JdbcAccountAdmin.LEARNER_TABLES.toSet(), "compare with ${latest.name}")
    }
}
