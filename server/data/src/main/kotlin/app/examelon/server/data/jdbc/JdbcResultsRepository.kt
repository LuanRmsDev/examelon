package app.examelon.server.data.jdbc

import app.examelon.server.domain.results.ResultsRepository
import app.examelon.shared.api.LevelSnapshot
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import java.sql.ResultSet
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class JdbcResultsRepository(private val dataSource: DataSource) : ResultsRepository {
    private val json = Json
    private val skillsSerializer = ListSerializer(SkillLevel.serializer())

    override fun saveResult(userId: String, result: TestResult, takenAt: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "INSERT INTO test_results (id, user_id, kind, taken_at, overall_cefr, overall_score, skills, duration_sec, exam, exam_score) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            ).use { st ->
                st.setString(1, result.id); st.setString(2, userId); st.setString(3, result.kind)
                st.setTimestamp(4, Timestamp.from(takenAt))
                st.setString(5, result.overall.cefr); st.setInt(6, result.overall.score)
                st.setString(7, json.encodeToString(skillsSerializer, result.skills)); st.setInt(8, result.durationSec)
                st.setString(9, result.exam); st.setString(10, result.examScore)
                st.executeUpdate()
            }
        }
    }

    override fun saveSnapshot(userId: String, id: String, snapshot: LevelSnapshot, changedAt: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement(
                "INSERT INTO level_snapshots (id, user_id, changed_at, overall_cefr, overall_score, skills) VALUES (?, ?, ?, ?, ?, ?)",
            ).use { st ->
                st.setString(1, id); st.setString(2, userId); st.setTimestamp(3, Timestamp.from(changedAt))
                st.setString(4, snapshot.overall.cefr); st.setInt(5, snapshot.overall.score)
                st.setString(6, json.encodeToString(skillsSerializer, snapshot.skills))
                st.executeUpdate()
            }
        }
    }

    override fun latestSnapshot(userId: String): LevelSnapshot? = snapshots(userId, 1, newestFirst = true).firstOrNull()

    override fun snapshots(userId: String, limit: Int): List<LevelSnapshot> = snapshots(userId, limit, newestFirst = false)

    /** The newest [limit] snapshots, returned oldest first unless [newestFirst]. */
    private fun snapshots(userId: String, limit: Int, newestFirst: Boolean): List<LevelSnapshot> = dataSource.connection.use { conn ->
        conn.prepareStatement(
            "SELECT changed_at, overall_cefr, overall_score, skills FROM level_snapshots WHERE user_id = ? ORDER BY changed_at DESC, id LIMIT ?",
        ).use { st ->
            st.setString(1, userId); st.setInt(2, limit)
            st.executeQuery().use { rs ->
                val newest = buildList { while (rs.next()) add(snapshot(rs)) }
                if (newestFirst) newest else newest.asReversed()
            }
        }
    }

    override fun results(userId: String, limit: Int): List<TestResult> = dataSource.connection.use { conn ->
        conn.prepareStatement(
            "SELECT id, kind, taken_at, overall_cefr, overall_score, skills, duration_sec, exam, exam_score FROM test_results WHERE user_id = ? ORDER BY taken_at DESC, id LIMIT ?",
        ).use { st ->
            st.setString(1, userId); st.setInt(2, limit)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            TestResult(
                                rs.getString(1), rs.getString(2), rs.getTimestamp(3).toInstant().toString(),
                                SkillLevel("overall", rs.getString(4), rs.getInt(5)),
                                json.decodeFromString(skillsSerializer, rs.getString(6)), rs.getInt(7),
                                exam = rs.getString(8), examScore = rs.getString(9),
                            ),
                        )
                    }
                }
            }
        }
    }

    override fun countResults(userId: String, kind: String): Int = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT COUNT(*) FROM test_results WHERE user_id = ? AND kind = ?").use { st ->
            st.setString(1, userId); st.setString(2, kind)
            st.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
        }
    }

    private fun snapshot(rs: ResultSet) = LevelSnapshot(
        rs.getTimestamp(1).toInstant().toString(), SkillLevel("overall", rs.getString(2), rs.getInt(3)), json.decodeFromString(skillsSerializer, rs.getString(4)),
    )
}
