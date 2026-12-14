package app.examelon.server.db

import java.sql.PreparedStatement
import java.sql.ResultSet
import java.time.Instant
import javax.sql.DataSource

data class ClipRow(
    val id: String,
    val exercise: String,
    val text: String,
    val accent: String,
    val length: String,
    val wordCount: Int,
    val durationMs: Int,
    val audioKey: String,
    val source: String,
    val sourceClip: String,
    val license: String,
    val active: Boolean,
    val checksum: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val updatedBy: String?,
    val voice: String = "human",
)

enum class ClipSort(val column: String) {
    ID("id"), TEXT("text"), ACCENT("accent"), DURATION("duration_ms"), WORDS("word_count"), UPDATED("updated_at")
}

data class ClipQuery(
    val text: String? = null,
    val accent: String? = null,
    val length: String? = null,
    val active: Boolean? = null,
    val sort: ClipSort = ClipSort.ID,
    val descending: Boolean = false,
    val page: Int = 1,
    val pageSize: Int = 25,
)

data class Page<T>(val items: List<T>, val total: Int, val page: Int, val pageSize: Int)

data class Count(val name: String, val count: Int)

data class ClipStats(
    val total: Int,
    val active: Int,
    val byAccent: List<Count>,
    val byLength: List<Count>,
    val byLicense: List<Count>,
    val avgDurationMs: Int?,
    val lastUpdated: Instant?,
)

/** What the admin dashboard needs from the `clips` table. Every statement is parameterized. */
interface ClipAdminRepository {
    fun list(exercise: String, query: ClipQuery): Page<ClipRow>
    fun get(id: String): ClipRow?
    fun all(exercise: String): List<ClipRow>
    fun insert(row: ClipRow)
    fun updateDetails(id: String, text: String, accent: String, length: String, wordCount: Int, license: String, source: String, voice: String, by: String): Boolean
    fun replaceAudio(id: String, audioKey: String, durationMs: Int, checksum: String, by: String): Boolean
    fun setActive(ids: List<String>, active: Boolean, by: String): Int
    fun delete(id: String): Boolean
    fun stats(exercise: String): ClipStats
    fun ping(): Boolean
    fun schemaVersion(): String?
}

class JdbcClipAdminRepository(private val dataSource: DataSource) : ClipAdminRepository {
    private val columns = "id, exercise, text, accent, length, word_count, duration_ms, audio_key, source, source_clip, " +
        "license, active, checksum_sha256, created_at, updated_at, updated_by, voice"

    override fun list(exercise: String, query: ClipQuery): Page<ClipRow> {
        val where = StringBuilder("exercise = ?")
        val args = mutableListOf<Any>(exercise)
        query.text?.trim()?.takeIf { it.isNotEmpty() }?.let {
            where.append(" AND (LOWER(text) LIKE ? ESCAPE '\\' OR LOWER(id) LIKE ? ESCAPE '\\')")
            val like = "%" + it.lowercase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            args += like; args += like
        }
        query.accent?.takeIf { it.isNotBlank() }?.let { where.append(" AND accent = ?"); args += it }
        query.length?.takeIf { it.isNotBlank() }?.let { where.append(" AND length = ?"); args += it }
        query.active?.let { where.append(" AND active = ?"); args += it }
        val pageSize = query.pageSize.coerceIn(1, 100)
        val page = query.page.coerceAtLeast(1)
        val order = "${query.sort.column} ${if (query.descending) "DESC" else "ASC"}, id ASC"
        return dataSource.connection.use { conn ->
            val total = conn.prepareStatement("SELECT COUNT(*) FROM clips WHERE $where").use { st ->
                bind(st, args); st.executeQuery().use { it.next(); it.getInt(1) }
            }
            val items = conn.prepareStatement("SELECT $columns FROM clips WHERE $where ORDER BY $order LIMIT ? OFFSET ?").use { st ->
                bind(st, args + pageSize + (page - 1) * pageSize)
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(row(rs)) } }
            }
            Page(items, total, page, pageSize)
        }
    }

    override fun get(id: String): ClipRow? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $columns FROM clips WHERE id = ?").use { st ->
            st.setString(1, id)
            st.executeQuery().use { rs -> if (rs.next()) row(rs) else null }
        }
    }

    override fun all(exercise: String): List<ClipRow> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $columns FROM clips WHERE exercise = ? ORDER BY id").use { st ->
            st.setString(1, exercise)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(row(rs)) } }
        }
    }

    override fun insert(row: ClipRow) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                """INSERT INTO clips (id, exercise, skill, language, text, accent, length, word_count, duration_ms, audio_key,
                   source, source_clip, license, active, checksum_sha256, updated_by, voice) VALUES (?, ?, 'speaking', 'en', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
            ).use { st ->
                bind(st, listOf(row.id, row.exercise, row.text, row.accent, row.length, row.wordCount, row.durationMs, row.audioKey,
                    row.source, row.sourceClip, row.license, row.active, row.checksum ?: NULL, row.updatedBy ?: NULL, row.voice))
                st.executeUpdate()
            }
        }
    }

    override fun updateDetails(id: String, text: String, accent: String, length: String, wordCount: Int, license: String, source: String, voice: String, by: String) =
        update("UPDATE clips SET text = ?, accent = ?, length = ?, word_count = ?, license = ?, source = ?, voice = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
            listOf(text, accent, length, wordCount, license, source, voice, by, id)) > 0

    override fun replaceAudio(id: String, audioKey: String, durationMs: Int, checksum: String, by: String) =
        update("UPDATE clips SET audio_key = ?, duration_ms = ?, checksum_sha256 = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
            listOf(audioKey, durationMs, checksum, by, id)) > 0

    override fun setActive(ids: List<String>, active: Boolean, by: String): Int {
        if (ids.isEmpty()) return 0
        val marks = ids.joinToString(",") { "?" }
        return update("UPDATE clips SET active = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP WHERE id IN ($marks)", listOf(active, by) + ids)
    }

    override fun delete(id: String) = update("DELETE FROM clips WHERE id = ?", listOf(id)) > 0

    override fun stats(exercise: String): ClipStats = dataSource.connection.use { conn ->
        fun counts(column: String, onlyActive: Boolean): List<Count> =
            conn.prepareStatement("SELECT $column, COUNT(*) FROM clips WHERE exercise = ?${if (onlyActive) " AND active = TRUE" else ""} GROUP BY $column").use { st ->
                st.setString(1, exercise)
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(Count(rs.getString(1), rs.getInt(2))) } }
            }.sortedWith(compareByDescending<Count> { it.count }.thenBy { it.name })
        val (total, active, avg, last) = conn.prepareStatement(
            "SELECT COUNT(*), COALESCE(SUM(CASE WHEN active THEN 1 ELSE 0 END), 0), AVG(duration_ms), MAX(updated_at) FROM clips WHERE exercise = ?",
        ).use { st ->
            st.setString(1, exercise)
            st.executeQuery().use { rs ->
                rs.next()
                Quad(rs.getInt(1), rs.getInt(2), rs.getDouble(3).takeIf { !rs.wasNull() }, rs.getTimestamp(4)?.toInstant())
            }
        }
        ClipStats(total, active, counts("accent", true), counts("length", true), counts("license", false), avg?.toInt(), last)
    }

    override fun ping(): Boolean = runCatching {
        dataSource.connection.use { c -> c.createStatement().use { it.executeQuery("SELECT 1").use { rs -> rs.next() } } }
    }.getOrDefault(false)

    override fun schemaVersion(): String? = runCatching {
        dataSource.connection.use { c ->
            c.createStatement().use { it.executeQuery("SELECT version FROM flyway_schema_history WHERE success = TRUE AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1").use { rs -> if (rs.next()) rs.getString(1) else null } }
        }
    }.getOrNull()

    private fun update(sql: String, args: List<Any>): Int = dataSource.connection.use { conn ->
        conn.prepareStatement(sql).use { st -> bind(st, args); st.executeUpdate() }
    }

    private object NULL
    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun bind(st: PreparedStatement, args: List<Any>) {
        args.forEachIndexed { i, v ->
            val n = i + 1
            when (v) {
                NULL -> st.setObject(n, null)
                is String -> st.setString(n, v)
                is Int -> st.setInt(n, v)
                is Boolean -> st.setBoolean(n, v)
                else -> error("Unsupported parameter ${v::class}")
            }
        }
    }

    private fun row(rs: ResultSet) = ClipRow(
        id = rs.getString("id"), exercise = rs.getString("exercise"), text = rs.getString("text"), accent = rs.getString("accent"),
        length = rs.getString("length"), wordCount = rs.getInt("word_count"), durationMs = rs.getInt("duration_ms"),
        audioKey = rs.getString("audio_key"), source = rs.getString("source"), sourceClip = rs.getString("source_clip"),
        license = rs.getString("license"), active = rs.getBoolean("active"), checksum = rs.getString("checksum_sha256"),
        createdAt = rs.getTimestamp("created_at").toInstant(), updatedAt = rs.getTimestamp("updated_at").toInstant(),
        updatedBy = rs.getString("updated_by"), voice = rs.getString("voice"),
    )
}

data class AuditEntry(val id: Long, val at: Instant, val actor: String, val action: String, val target: String?, val detail: String?, val ip: String?)

/** Append-only record of what admins did. */
interface AuditLog {
    fun record(actor: String, action: String, target: String? = null, detail: String? = null, ip: String? = null)
    fun list(page: Int, pageSize: Int, action: String? = null): Page<AuditEntry>
}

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
