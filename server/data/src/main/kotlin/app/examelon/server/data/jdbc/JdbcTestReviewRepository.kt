package app.examelon.server.data.jdbc

import app.examelon.server.domain.results.TestReviewRepository
import app.examelon.shared.api.ReviewQuestion
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class JdbcTestReviewRepository(private val dataSource: DataSource) : TestReviewRepository {
    private val serializer = ListSerializer(ReviewQuestion.serializer())
    private val json = Json { ignoreUnknownKeys = true }

    override fun save(userId: String, resultId: String, questions: List<ReviewQuestion>, at: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("INSERT INTO test_reviews (result_id, user_id, created_at, questions) VALUES (?, ?, ?, ?)").use { st ->
                st.setString(1, resultId); st.setString(2, userId); st.setTimestamp(3, Timestamp.from(at))
                st.setString(4, json.encodeToString(serializer, questions))
                st.executeUpdate()
            }
        }
    }

    override fun find(userId: String, resultId: String): List<ReviewQuestion>? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT questions FROM test_reviews WHERE result_id = ? AND user_id = ?").use { st ->
            st.setString(1, resultId); st.setString(2, userId)
            st.executeQuery().use { rs -> if (rs.next()) json.decodeFromString(serializer, rs.getString(1)) else null }
        }
    }

    override fun reviewedIds(userId: String): Set<String> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT result_id FROM test_reviews WHERE user_id = ?").use { st ->
            st.setString(1, userId)
            st.executeQuery().use { rs -> buildSet { while (rs.next()) add(rs.getString(1)) } }
        }
    }
}
