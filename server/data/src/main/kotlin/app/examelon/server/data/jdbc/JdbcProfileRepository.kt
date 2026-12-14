package app.examelon.server.data.jdbc

import app.examelon.server.domain.profile.ProfileRepository
import app.examelon.shared.api.ProfileRequest
import javax.sql.DataSource

class JdbcProfileRepository(private val dataSource: DataSource) : ProfileRepository {
    override fun find(userId: String): ProfileRequest? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT native_language, goals, target_exam, daily_minutes, display_name, birth_year, country FROM learner_profiles WHERE user_id = ?").use { st ->
            st.setString(1, userId)
            st.executeQuery().use { rs ->
                if (rs.next()) ProfileRequest(rs.getString(1), rs.getString(2).split(','), rs.getString(3), rs.getInt(4), rs.getString(5), rs.getInt(6), rs.getString(7)) else null
            }
        }
    }

    override fun save(userId: String, profile: ProfileRequest) {
        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(
                "UPDATE learner_profiles SET native_language = ?, goals = ?, target_exam = ?, daily_minutes = ?, display_name = ?, birth_year = ?, country = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?",
            ).use { st -> bind(st, userId, profile); st.executeUpdate() }
            if (updated == 0) {
                conn.prepareStatement(
                    "INSERT INTO learner_profiles (native_language, goals, target_exam, daily_minutes, display_name, birth_year, country, user_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                ).use { st -> bind(st, userId, profile); st.executeUpdate() }
            }
        }
    }

    private fun bind(st: java.sql.PreparedStatement, userId: String, p: ProfileRequest) {
        st.setString(1, p.nativeLanguage)
        st.setString(2, p.goals.joinToString(","))
        st.setString(3, p.targetExam)
        st.setInt(4, p.dailyMinutes)
        st.setString(5, p.displayName)
        st.setInt(6, p.birthYear)
        st.setString(7, p.country)
        st.setString(8, userId)
    }
}
