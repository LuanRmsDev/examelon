package app.examelon.server.data.jdbc

import app.examelon.server.core.SessionCheck
import java.sql.SQLException
import java.util.UUID
import javax.sql.DataSource
import org.slf4j.LoggerFactory

/**
 * Asks Supabase's `auth.sessions` table whether a session is still there. Deleting an account, signing out and
 * "sign out everywhere" all remove the row, so the token stops working at once, not when it expires.
 *
 * One lookup by primary key per authenticated request. If the database cannot be reached the token is accepted
 * (its signature and expiry were already checked): a database outage should not also log every learner out.
 */
class JdbcSessionCheck(private val dataSource: DataSource) : SessionCheck {
    private val log = LoggerFactory.getLogger(JdbcSessionCheck::class.java)

    override fun isActive(sessionId: String): Boolean {
        val id = runCatching { UUID.fromString(sessionId) }.getOrNull() ?: return false
        return try {
            dataSource.connection.use { conn ->
                conn.prepareStatement("SELECT 1 FROM auth.sessions WHERE id = ?").use { st ->
                    st.setObject(1, id)
                    st.executeQuery().use { it.next() }
                }
            }
        } catch (e: SQLException) {
            log.warn("Could not check the session, accepting the token", e)
            true
        }
    }
}
