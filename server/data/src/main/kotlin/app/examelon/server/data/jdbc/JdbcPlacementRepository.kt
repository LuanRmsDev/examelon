package app.examelon.server.data.jdbc

import app.examelon.server.domain.placement.IssuedClip
import app.examelon.server.domain.placement.IssuedPart
import app.examelon.server.domain.placement.PlacementRepository
import app.examelon.server.domain.placement.SpeakingSlot
import app.examelon.server.domain.placement.StoredPlacementSession
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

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

    override fun createSpeaking(sessionId: String, userId: String, clips: List<IssuedClip>) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("INSERT INTO placement_speaking (session_id, idx, user_id, clip_id, level) VALUES (?, ?, ?, ?, ?)").use { st ->
                clips.forEachIndexed { i, c ->
                    st.setString(1, sessionId); st.setInt(2, i); st.setString(3, userId); st.setString(4, c.clipId); st.setString(5, c.level)
                    st.addBatch()
                }
                st.executeBatch()
            }
        }
    }

    override fun speaking(userId: String, sessionId: String): List<SpeakingSlot> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT idx, clip_id, level, result FROM placement_speaking WHERE session_id = ? AND user_id = ? ORDER BY idx").use { st ->
            st.setString(1, sessionId); st.setString(2, userId)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(SpeakingSlot(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4))) } }
        }
    }

    override fun recordSpeaking(userId: String, sessionId: String, index: Int, resultJson: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("UPDATE placement_speaking SET result = ? WHERE session_id = ? AND idx = ? AND user_id = ? AND result IS NULL").use { st ->
            st.setString(1, resultJson); st.setString(2, sessionId); st.setInt(3, index); st.setString(4, userId)
            st.executeUpdate() == 1
        }
    }

    override fun purgeBefore(before: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM placement_speaking WHERE session_id IN (SELECT id FROM placement_sessions WHERE created_at < ?)").use { st ->
                st.setTimestamp(1, Timestamp.from(before))
                st.executeUpdate()
            }
            conn.prepareStatement("DELETE FROM placement_sessions WHERE created_at < ?").use { st ->
                st.setTimestamp(1, Timestamp.from(before))
                st.executeUpdate()
            }
        }
    }
}
