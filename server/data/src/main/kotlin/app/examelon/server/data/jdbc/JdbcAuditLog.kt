package app.examelon.server.data.jdbc

import app.examelon.server.domain.admin.AuditEntry
import app.examelon.server.domain.admin.AuditLog
import app.examelon.server.domain.listenrepeat.Page
import javax.sql.DataSource

class JdbcAuditLog(private val dataSource: DataSource) : AuditLog {
    override fun record(actor: String, action: String, target: String?, detail: String?, ip: String?) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("INSERT INTO admin_audit_log (actor, action, target, detail, ip) VALUES (?, ?, ?, ?, ?)").use { st ->
                st.setString(1, actor.take(254)); st.setString(2, action.take(64)); st.setString(3, target?.take(255))
                st.setString(4, detail?.take(4000)); st.setString(5, ip?.take(64))
                st.executeUpdate()
            }
        }
    }

    override fun list(page: Int, pageSize: Int, action: String?): Page<AuditEntry> {
        val size = pageSize.coerceIn(1, 100)
        val number = page.coerceAtLeast(1)
        val filter = if (action.isNullOrBlank()) "" else " WHERE action = ?"
        return dataSource.connection.use { conn ->
            val total = conn.prepareStatement("SELECT COUNT(*) FROM admin_audit_log$filter").use { st ->
                if (filter.isNotEmpty()) st.setString(1, action)
                st.executeQuery().use { it.next(); it.getInt(1) }
            }
            val items = conn.prepareStatement(
                "SELECT id, occurred_at, actor, action, target, detail, ip FROM admin_audit_log$filter ORDER BY id DESC LIMIT ? OFFSET ?",
            ).use { st ->
                var n = 1
                if (filter.isNotEmpty()) st.setString(n++, action)
                st.setInt(n++, size); st.setInt(n, (number - 1) * size)
                st.executeQuery().use { rs ->
                    buildList {
                        while (rs.next()) add(AuditEntry(rs.getLong(1), rs.getTimestamp(2).toInstant(), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6), rs.getString(7)))
                    }
                }
            }
            Page(items, total, number, size)
        }
    }
}
