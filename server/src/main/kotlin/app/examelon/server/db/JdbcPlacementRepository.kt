package app.examelon.server.db

import app.examelon.server.placement.IssuedPart
import app.examelon.server.placement.PlacementRepository
import app.examelon.server.placement.StoredPlacementSession
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource

class JdbcPlacementRepository(private val dataSource: DataSource) : PlacementRepository {
    private val partsSerializer = ListSerializer(IssuedPart.serializer())

    override fun create(session: StoredPlacementSession) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("INSERT INTO placement_sessions (id, user_id, created_at, parts) VALUES (?, ?, ?, ?)").use { st ->
                st.setString(1, session.id); st.setString(2, session.userId); st.setTimestamp(3, Timestamp.from(session.createdAt))
                st.setString(4, Json.encodeToString(partsSerializer, session.parts))
                st.executeUpdate()
            }
        }
    }

    override fun open(userId: String, id: String, notBefore: Instant): StoredPlacementSession? = dataSource.connection.use { conn ->
        conn.prepareStatement(
            "SELECT created_at, parts FROM placement_sessions WHERE id = ? AND user_id = ? AND submitted_at IS NULL AND created_at >= ?",
        ).use { st ->
            st.setString(1, id); st.setString(2, userId); st.setTimestamp(3, Timestamp.from(notBefore))
            st.executeQuery().use { rs ->
                if (rs.next()) StoredPlacementSession(id, userId, rs.getTimestamp(1).toInstant(), Json.decodeFromString(partsSerializer, rs.getString(2))) else null
            }
        }
    }

    override fun claim(userId: String, id: String, at: Instant): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("UPDATE placement_sessions SET submitted_at = ? WHERE id = ? AND user_id = ? AND submitted_at IS NULL").use { st ->
            st.setTimestamp(1, Timestamp.from(at)); st.setString(2, id); st.setString(3, userId)
            st.executeUpdate() == 1
        }
    }

    override fun purgeBefore(before: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM placement_sessions WHERE created_at < ?").use { st ->
                st.setTimestamp(1, Timestamp.from(before))
                st.executeUpdate()
            }
        }
    }
}
