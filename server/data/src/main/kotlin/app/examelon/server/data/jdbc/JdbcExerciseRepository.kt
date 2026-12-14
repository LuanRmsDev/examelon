package app.examelon.server.data.jdbc

import app.examelon.server.domain.exercises.ExerciseRepository
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.SetRow
import app.examelon.server.domain.exercises.StoredExerciseAttempt
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.shared.api.ExerciseSkill
import java.sql.ResultSet
import java.time.Instant
import javax.sql.DataSource
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class JdbcExerciseRepository(private val dataSource: DataSource) : ExerciseRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val strings = ListSerializer(String.serializer())
    private val itemsSerializer = ListSerializer(ItemFields.serializer())

    override fun publishedRows(skill: ExerciseSkill): List<SetRow> = rows("WHERE status = 'published' AND skill = ?") { it.setString(1, skill.wire) }

    override fun publishedRows(skills: List<ExerciseSkill>): List<SetRow> {
        if (skills.isEmpty()) return emptyList()
        return rows("WHERE status = 'published' AND skill IN (${placeholders(skills.size)})") { st -> skills.forEachIndexed { i, k -> st.setString(i + 1, k.wire) } }
    }

    override fun sets(ids: List<String>): List<StoredSet> {
        if (ids.isEmpty()) return emptyList()
        return dataSource.connection.use { conn ->
            conn.prepareStatement("SELECT id, skill, title, topic, level, exams, instructions, passage, time_limit_sec, items, status FROM exercise_sets WHERE id IN (${placeholders(ids.size)})").use { st ->
                ids.forEachIndexed { i, id -> st.setString(i + 1, id) }
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(stored(rs)) } }
            }
        }
    }

    /** `?, ?, ?`: the number comes from the code, the values are always bound. */
    private fun placeholders(n: Int) = List(n) { "?" }.joinToString(", ")

    override fun allRows(): List<SetRow> = rows("") {}

    private fun rows(where: String, bind: (java.sql.PreparedStatement) -> Unit): List<SetRow> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $ROW_COLUMNS FROM exercise_sets $where ORDER BY skill, id").use { st ->
            bind(st)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        SetRow(
                            rs.getString("id"), requireNotNull(ExerciseSkill.fromWire(rs.getString("skill"))), rs.getString("title"),
                            rs.getString("topic"), rs.getString("level"), json.decodeFromString(strings, rs.getString("exams")),
                            rs.getInt("has_passage") == 1, rs.getInt("time_limit_sec").takeUnless { rs.wasNull() },
                            rs.getInt("item_count"), rs.getString("status"),
                        ),
                    )
                }
            }
        }
    }

    override fun set(id: String): StoredSet? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT id, skill, title, topic, level, exams, instructions, passage, time_limit_sec, items, status FROM exercise_sets WHERE id = ?").use { st ->
            st.setString(1, id)
            st.executeQuery().use { rs -> if (rs.next()) stored(rs) else null }
        }
    }

    override fun saveSet(s: StoredSet) {
        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(
                "UPDATE exercise_sets SET skill = ?, title = ?, topic = ?, level = ?, exams = ?, instructions = ?, passage = ?, time_limit_sec = ?, items = ?, item_count = ?, status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?",
            ).use { st -> bind(st, s); st.executeUpdate() }
            if (updated == 0) {
                conn.prepareStatement(
                    "INSERT INTO exercise_sets (skill, title, topic, level, exams, instructions, passage, time_limit_sec, items, item_count, status, id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ).use { st -> bind(st, s); st.executeUpdate() }
            }
        }
    }

    /** Binds the columns in the order both statements list them, the id last. */
    private fun bind(st: java.sql.PreparedStatement, s: StoredSet) {
        st.setString(1, s.skill.wire); st.setString(2, s.title); st.setString(3, s.topic); st.setString(4, s.level)
        st.setString(5, json.encodeToString(strings, s.exams)); st.setString(6, s.instructions)
        if (s.passage == null) st.setNull(7, java.sql.Types.VARCHAR) else st.setString(7, s.passage)
        val limit = s.timeLimitSec
        if (limit == null) st.setNull(8, java.sql.Types.INTEGER) else st.setInt(8, limit)
        st.setString(9, json.encodeToString(itemsSerializer, s.items)); st.setInt(10, s.items.size)
        st.setString(11, s.status); st.setString(12, s.id)
    }

    override fun setStatus(id: String, status: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("UPDATE exercise_sets SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?").use { st ->
            st.setString(1, status); st.setString(2, id)
            st.executeUpdate() > 0
        }
    }

    override fun setHasAttempts(id: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT 1 FROM exercise_attempts WHERE set_id = ? LIMIT 1").use { st ->
            st.setString(1, id)
            st.executeQuery().use { it.next() }
        }
    }

    override fun attemptCounts(): Map<String, Int> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT set_id, COUNT(*) FROM exercise_attempts GROUP BY set_id").use { st ->
            st.executeQuery().use { rs -> buildMap { while (rs.next()) put(rs.getString(1), rs.getInt(2)) } }
        }
    }

    override fun deleteSet(id: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM exercise_sets WHERE id = ?").use { st -> st.setString(1, id); st.executeUpdate() }
        }
    }

    override fun saveAttempt(id: String, userId: String, setId: String, mode: String, earned: Double, max: Double, durationSec: Int, answersJson: String, at: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "INSERT INTO exercise_attempts (id, user_id, set_id, mode, earned, max_score, duration_sec, answers, finished_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            ).use { st ->
                st.setString(1, id); st.setString(2, userId); st.setString(3, setId); st.setString(4, mode)
                st.setDouble(5, earned); st.setDouble(6, max); st.setInt(7, durationSec); st.setString(8, answersJson)
                st.setTimestamp(9, java.sql.Timestamp.from(at))
                st.executeUpdate()
            }
        }
    }

    override fun attempts(userId: String, limit: Int): List<StoredExerciseAttempt> = dataSource.connection.use { conn ->
        conn.prepareStatement(
            "SELECT a.id, a.set_id, s.title, s.skill, a.earned, a.max_score, a.finished_at FROM exercise_attempts a " +
                "JOIN exercise_sets s ON s.id = a.set_id WHERE a.user_id = ? ORDER BY a.finished_at DESC, a.id LIMIT ?",
        ).use { st ->
            st.setString(1, userId); st.setInt(2, limit)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        StoredExerciseAttempt(
                            rs.getString(1), rs.getString(2), rs.getString(3), requireNotNull(ExerciseSkill.fromWire(rs.getString(4))),
                            rs.getDouble(5), rs.getDouble(6), rs.getTimestamp(7).toInstant(),
                        ),
                    )
                }
            }
        }
    }

    private fun stored(rs: ResultSet) = StoredSet(
        id = rs.getString("id"), skill = requireNotNull(ExerciseSkill.fromWire(rs.getString("skill"))), title = rs.getString("title"),
        topic = rs.getString("topic"), level = rs.getString("level"), exams = json.decodeFromString(strings, rs.getString("exams")),
        instructions = rs.getString("instructions"), passage = rs.getString("passage"),
        timeLimitSec = rs.getInt("time_limit_sec").takeUnless { rs.wasNull() },
        items = json.decodeFromString(itemsSerializer, rs.getString("items")), status = rs.getString("status"),
    )

    private companion object {
        const val ROW_COLUMNS = "id, skill, title, topic, level, exams, CASE WHEN passage IS NULL THEN 0 ELSE 1 END AS has_passage, time_limit_sec, item_count, status"
    }
}
