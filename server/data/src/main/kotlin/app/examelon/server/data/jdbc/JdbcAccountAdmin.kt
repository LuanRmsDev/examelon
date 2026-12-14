package app.examelon.server.data.jdbc

import app.examelon.server.domain.plan.AccountsUnavailable
import app.examelon.server.domain.users.AccountAdmin
import java.sql.Connection
import java.sql.SQLException
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import javax.sql.DataSource
import org.slf4j.LoggerFactory

/**
 * Suspends and deletes accounts by writing to `auth.users` with the server's database role. Deleting does what the learner's own
 * `delete_own_account` does (every table that holds their data, then the account) so the two never drift apart: when a table that
 * holds learner data is added, add it to [LEARNER_TABLES] and to that function.
 */
class JdbcAccountAdmin(private val dataSource: DataSource) : AccountAdmin {
    private val log = LoggerFactory.getLogger(JdbcAccountAdmin::class.java)

    override fun setSuspended(id: String, suspended: Boolean): Boolean {
        val uuid = UUID.fromString(id)
        return try {
            dataSource.connection.use { conn ->
                conn.autoCommit = false
                try {
                    val changed = conn.prepareStatement("UPDATE auth.users SET banned_until = ? WHERE id = ? AND deleted_at IS NULL").use { st ->
                        if (suspended) st.setTimestamp(1, Timestamp.from(FOREVER)) else st.setNull(1, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                        st.setObject(2, uuid)
                        st.executeUpdate()
                    }
                    // Without a session there is no refresh, so a blocked learner cannot get a new access token.
                    if (changed == 1 && suspended) conn.prepareStatement("DELETE FROM auth.sessions WHERE user_id = ?").use { st -> st.setObject(1, uuid); st.executeUpdate() }
                    conn.commit()
                    changed == 1
                } catch (e: Exception) { conn.rollback(); throw e }
            }
        } catch (e: SQLException) {
            log.warn("Could not change the account", e)
            throw AccountsUnavailable("The account could not be changed. Check the server log.")
        }
    }

    override fun delete(id: String): Boolean {
        val uuid = UUID.fromString(id)
        return try {
            dataSource.connection.use { conn ->
                conn.autoCommit = false
                try {
                    LEARNER_TABLES.forEach { table -> deleteRows(conn, table, id) }
                    val removed = conn.prepareStatement("DELETE FROM auth.users WHERE id = ?").use { st -> st.setObject(1, uuid); st.executeUpdate() }
                    conn.commit()
                    removed == 1
                } catch (e: Exception) { conn.rollback(); throw e }
            }
        } catch (e: SQLException) {
            log.warn("Could not delete the account", e)
            throw AccountsUnavailable("The account could not be deleted. Nothing was changed. Check the server log.")
        }
    }

    private fun deleteRows(conn: Connection, table: String, id: String) {
        conn.prepareStatement("DELETE FROM $table WHERE user_id = ?").use { st -> st.setString(1, id); st.executeUpdate() }
    }

    companion object {
        /** Every table with a `user_id` column that holds a learner's data. Names are fixed here, never built from input. */
        val LEARNER_TABLES = listOf(
            "listening_attempts", "speaking_attempts", "exercise_attempts", "subscriptions", "usage_counters", "test_results", "test_reviews",
            "level_snapshots", "placement_speaking", "placement_sessions", "mock_sessions", "learner_profiles",
        )
        private val FOREVER: Instant = Instant.parse("2999-12-31T00:00:00Z")
    }
}
