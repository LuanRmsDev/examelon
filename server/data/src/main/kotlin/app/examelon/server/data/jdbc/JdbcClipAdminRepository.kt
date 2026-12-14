package app.examelon.server.data.jdbc

import app.examelon.server.domain.listenrepeat.ClipAdminRepository
import app.examelon.server.domain.listenrepeat.ClipQuery
import app.examelon.server.domain.listenrepeat.ClipRow
import app.examelon.server.domain.listenrepeat.ClipStats
import app.examelon.server.domain.listenrepeat.Count
import app.examelon.server.domain.listenrepeat.Page
import java.sql.PreparedStatement
import java.sql.ResultSet
import javax.sql.DataSource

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
