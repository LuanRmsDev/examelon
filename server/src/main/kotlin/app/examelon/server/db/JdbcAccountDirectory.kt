package app.examelon.server.db

import app.examelon.server.plan.AccountDirectory
import app.examelon.server.plan.AccountRef
import org.slf4j.LoggerFactory
import java.sql.SQLException
import java.util.UUID
import javax.sql.DataSource

/**
 * Reads `auth.users` (Supabase's list of accounts), read-only, the same way [JdbcSessionCheck] reads `auth.sessions`.
 * If the table cannot be read the answer is "not found": the dashboard still works with user ids.
 */
class JdbcAccountDirectory(private val dataSource: DataSource) : AccountDirectory {
    private val log = LoggerFactory.getLogger(JdbcAccountDirectory::class.java)

    override fun findByEmail(email: String): AccountRef? = try {
        dataSource.connection.use { conn ->
            conn.prepareStatement("SELECT id, email FROM auth.users WHERE lower(email) = ? AND deleted_at IS NULL LIMIT 1").use { st ->
                st.setString(1, email.lowercase())
                st.executeQuery().use { rs -> if (rs.next()) AccountRef(rs.getString(1), rs.getString(2)) else null }
            }
        }
    } catch (e: SQLException) {
        log.warn("Could not read auth.users", e)
        null
    }

    override fun emailsOf(ids: Collection<String>): Map<String, String> {
        val uuids = ids.mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }.distinct().take(MAX_IDS)
        if (uuids.isEmpty()) return emptyMap()
        return try {
            dataSource.connection.use { conn ->
                conn.prepareStatement("SELECT id, email FROM auth.users WHERE id IN (${uuids.joinToString(",") { "?" }})").use { st ->
                    uuids.forEachIndexed { i, id -> st.setObject(i + 1, id) }
                    st.executeQuery().use { rs -> buildMap { while (rs.next()) rs.getString(2)?.let { put(rs.getString(1), it) } } }
                }
            }
        } catch (e: SQLException) {
            log.warn("Could not read auth.users", e)
            emptyMap()
        }
    }

    private companion object { const val MAX_IDS = 200 }
}
