package app.examelon.server.data.jdbc

import app.examelon.server.domain.speaking.SpeakingRepository
import app.examelon.server.domain.speaking.StoredPrompt
import app.examelon.server.domain.speaking.StoredSpeakingAttempt
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingTask
import java.sql.ResultSet
import java.time.Instant
import javax.sql.DataSource
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class JdbcSpeakingRepository(private val dataSource: DataSource) : SpeakingRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val strings = ListSerializer(String.serializer())

    override fun publishedIds(task: SpeakingTask?): List<String> = dataSource.connection.use { conn ->
        val where = "status = 'published'" + if (task != null) " AND task = ?" else ""
        conn.prepareStatement("SELECT id FROM speaking_prompts WHERE $where ORDER BY id").use { st ->
            if (task != null) st.setString(1, task.wire)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }
    }

    override fun publishedByIds(ids: Collection<String>): List<StoredPrompt> {
        if (ids.isEmpty()) return emptyList()
        return dataSource.connection.use { conn ->
            conn.prepareStatement("SELECT $COLUMNS FROM speaking_prompts WHERE status = 'published' AND id IN (${ids.joinToString { "?" }})").use { st ->
                ids.forEachIndexed { i, id -> st.setString(i + 1, id) }
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(prompt(rs)) } }
            }
        }
    }

    override fun allPrompts(): List<StoredPrompt> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM speaking_prompts ORDER BY task, id").use { st ->
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(prompt(rs)) } }
        }
    }

    override fun prompt(id: String): StoredPrompt? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM speaking_prompts WHERE id = ?").use { st ->
            st.setString(1, id)
            st.executeQuery().use { rs -> if (rs.next()) prompt(rs) else null }
        }
    }

    override fun savePrompt(p: StoredPrompt) {
        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(
                "UPDATE speaking_prompts SET task = ?, title = ?, text = ?, level = ?, exams = ?, prep_seconds = ?, response_seconds = ?, status = ?, answers = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
            ).use { st ->
                bind(st, p)
                st.executeUpdate()
            }
            if (updated == 0) {
                conn.prepareStatement(
                    "INSERT INTO speaking_prompts (task, title, text, level, exams, prep_seconds, response_seconds, status, answers, id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ).use { st -> bind(st, p); st.executeUpdate() }
            }
        }
    }

    /** Binds the columns in the order both statements list them, the id last. */
    private fun bind(st: java.sql.PreparedStatement, p: StoredPrompt) {
        st.setString(1, p.task.wire); st.setString(2, p.title); st.setString(3, p.text); st.setString(4, p.level)
        st.setString(5, json.encodeToString(strings, p.exams)); st.setInt(6, p.prepSeconds); st.setInt(7, p.responseSeconds)
        st.setString(8, p.status); st.setString(9, json.encodeToString(strings, p.answers)); st.setString(10, p.id)
    }

    override fun setStatus(id: String, status: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("UPDATE speaking_prompts SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?").use { st ->
            st.setString(1, status); st.setString(2, id)
            st.executeUpdate() > 0
        }
    }

    override fun promptHasAttempts(id: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT 1 FROM speaking_attempts WHERE prompt_id = ? LIMIT 1").use { st ->
            st.setString(1, id)
            st.executeQuery().use { it.next() }
        }
    }

    override fun attemptCounts(): Map<String, Int> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT prompt_id, COUNT(*) FROM speaking_attempts GROUP BY prompt_id").use { st ->
            st.executeQuery().use { rs -> buildMap { while (rs.next()) put(rs.getString(1), rs.getInt(2)) } }
        }
    }

    override fun deletePrompt(id: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM speaking_prompts WHERE id = ?").use { st -> st.setString(1, id); st.executeUpdate() }
        }
    }

    override fun saveAttempt(userId: String, feedback: SpeakingFeedback, at: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "INSERT INTO speaking_attempts (id, user_id, prompt_id, task, transcript, overall, level, duration_ms, feedback, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            ).use { st ->
                st.setString(1, feedback.attemptId); st.setString(2, userId); st.setString(3, feedback.promptId)
                st.setString(4, feedback.task.wire); st.setString(5, feedback.transcript); st.setInt(6, feedback.overall)
                st.setString(7, feedback.level); st.setInt(8, feedback.stats.durationMs)
                st.setString(9, json.encodeToString(SpeakingFeedback.serializer(), feedback))
                st.setTimestamp(10, java.sql.Timestamp.from(at))
                st.executeUpdate()
            }
        }
    }

    override fun attempts(userId: String, limit: Int): List<StoredSpeakingAttempt> = dataSource.connection.use { conn ->
        conn.prepareStatement(
            "SELECT a.id, a.prompt_id, a.task, p.title, a.overall, a.level, a.transcript, a.created_at FROM speaking_attempts a " +
                "JOIN speaking_prompts p ON p.id = a.prompt_id WHERE a.user_id = ? ORDER BY a.created_at DESC, a.id LIMIT ?",
        ).use { st ->
            st.setString(1, userId); st.setInt(2, limit)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        StoredSpeakingAttempt(
                            rs.getString(1), rs.getString(2), requireNotNull(SpeakingTask.fromWire(rs.getString(3))), rs.getString(4),
                            rs.getInt(5), rs.getString(6), rs.getString(7), rs.getTimestamp(8).toInstant(),
                        ),
                    )
                }
            }
        }
    }

    override fun feedback(userId: String, attemptId: String): SpeakingFeedback? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT feedback FROM speaking_attempts WHERE id = ? AND user_id = ?").use { st ->
            st.setString(1, attemptId); st.setString(2, userId)
            st.executeQuery().use { rs -> if (rs.next()) json.decodeFromString(SpeakingFeedback.serializer(), rs.getString(1)) else null }
        }
    }

    override fun deleteAttempt(userId: String, attemptId: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("DELETE FROM speaking_attempts WHERE id = ? AND user_id = ?").use { st ->
            st.setString(1, attemptId); st.setString(2, userId)
            st.executeUpdate() > 0
        }
    }

    private fun prompt(rs: ResultSet) = StoredPrompt(
        id = rs.getString("id"),
        task = requireNotNull(SpeakingTask.fromWire(rs.getString("task"))),
        title = rs.getString("title"),
        text = rs.getString("text"),
        level = rs.getString("level"),
        exams = json.decodeFromString(strings, rs.getString("exams")),
        prepSeconds = rs.getInt("prep_seconds"),
        responseSeconds = rs.getInt("response_seconds"),
        status = rs.getString("status"),
        answers = json.decodeFromString(strings, rs.getString("answers")),
    )

    private companion object {
        const val COLUMNS = "id, task, title, text, level, exams, prep_seconds, response_seconds, status, answers"
    }
}
