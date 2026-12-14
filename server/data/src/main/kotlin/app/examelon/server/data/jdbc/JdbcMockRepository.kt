package app.examelon.server.data.jdbc

import app.examelon.server.domain.mock.MockRepository
import app.examelon.server.domain.mock.MockState
import app.examelon.server.domain.mock.StoredMock
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource
import kotlinx.serialization.json.Json

class JdbcMockRepository(private val dataSource: DataSource) : MockRepository {
    override fun create(mock: StoredMock) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("INSERT INTO mock_sessions (id, user_id, exam, created_at, state) VALUES (?, ?, ?, ?, ?)").use { st ->
                st.setString(1, mock.id); st.setString(2, mock.userId); st.setString(3, mock.exam)
                st.setTimestamp(4, Timestamp.from(mock.createdAt)); st.setString(5, Json.encodeToString(MockState.serializer(), mock.state))
                st.executeUpdate()
            }
        }
    }

    override fun open(userId: String, id: String, notBefore: Instant): StoredMock? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT exam, created_at, state FROM mock_sessions WHERE id = ? AND user_id = ? AND finished_at IS NULL AND created_at >= ?").use { st ->
            st.setString(1, id); st.setString(2, userId); st.setTimestamp(3, Timestamp.from(notBefore))
            st.executeQuery().use { rs ->
                if (rs.next()) StoredMock(id, userId, rs.getString(1), rs.getTimestamp(2).toInstant(), Json.decodeFromString(MockState.serializer(), rs.getString(3))) else null
            }
        }
    }

    override fun save(userId: String, id: String, state: MockState) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("UPDATE mock_sessions SET state = ? WHERE id = ? AND user_id = ? AND finished_at IS NULL").use { st ->
                st.setString(1, Json.encodeToString(MockState.serializer(), state)); st.setString(2, id); st.setString(3, userId)
                st.executeUpdate()
            }
        }
    }

    override fun claim(userId: String, id: String, at: Instant): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("UPDATE mock_sessions SET finished_at = ? WHERE id = ? AND user_id = ? AND finished_at IS NULL").use { st ->
            st.setTimestamp(1, Timestamp.from(at)); st.setString(2, id); st.setString(3, userId)
            st.executeUpdate() == 1
        }
    }

    override fun purgeBefore(before: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM mock_sessions WHERE created_at < ?").use { st ->
                st.setTimestamp(1, Timestamp.from(before))
                st.executeUpdate()
            }
        }
    }
}
