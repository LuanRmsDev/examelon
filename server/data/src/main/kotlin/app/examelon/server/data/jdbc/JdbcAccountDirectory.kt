package app.examelon.server.data.jdbc

import app.examelon.server.domain.plan.AccountDirectory
import app.examelon.server.domain.plan.AccountInfo
import app.examelon.server.domain.plan.AccountPage
import app.examelon.server.domain.plan.AccountRef
import app.examelon.server.domain.plan.AccountsUnavailable
import java.sql.SQLException
import java.util.UUID
import javax.sql.DataSource
import org.slf4j.LoggerFactory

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

    override fun list(query: String, limit: Int, offset: Int): AccountPage = try {
        val like = "%" + query.lowercase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        dataSource.connection.use { conn ->
            val total = conn.prepareStatement("SELECT count(*) FROM auth.users WHERE deleted_at IS NULL AND lower(coalesce(email, '')) LIKE ? ESCAPE '\\'").use { st ->
                st.setString(1, like)
                st.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
            val rows = conn.prepareStatement(
                "SELECT id, email, created_at, last_sign_in_at, (banned_until IS NOT NULL AND banned_until > CURRENT_TIMESTAMP) FROM auth.users WHERE deleted_at IS NULL AND lower(coalesce(email, '')) LIKE ? ESCAPE '\\' " +
                    "ORDER BY created_at DESC, id LIMIT ? OFFSET ?",
            ).use { st ->
                st.setString(1, like); st.setInt(2, limit); st.setInt(3, offset)
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(AccountInfo(rs.getString(1), rs.getString(2).orEmpty(), rs.getTimestamp(3)?.toInstant()?.toString(), rs.getTimestamp(4)?.toInstant()?.toString(), rs.getBoolean(5))) } }
            }
            AccountPage(total, rows)
        }
    } catch (e: SQLException) {
        log.warn("Could not read auth.users", e)
        throw AccountsUnavailable("The list of learners could not be read from the database. Check the server log.")
    }

    override fun find(id: String): AccountInfo? {
        val uuid = runCatching { UUID.fromString(id) }.getOrNull() ?: return null
        return try {
            dataSource.connection.use { conn ->
                conn.prepareStatement("SELECT id, email, created_at, last_sign_in_at, (banned_until IS NOT NULL AND banned_until > CURRENT_TIMESTAMP) FROM auth.users WHERE id = ? AND deleted_at IS NULL").use { st ->
                    st.setObject(1, uuid)
                    st.executeQuery().use { rs ->
                        if (rs.next()) AccountInfo(rs.getString(1), rs.getString(2).orEmpty(), rs.getTimestamp(3)?.toInstant()?.toString(), rs.getTimestamp(4)?.toInstant()?.toString(), rs.getBoolean(5)) else null
                    }
                }
            }
        } catch (e: SQLException) {
            log.warn("Could not read auth.users", e)
            throw AccountsUnavailable("The learner could not be read from the database. Check the server log.")
        }
    }

    private companion object { const val MAX_IDS = 200 }
}
