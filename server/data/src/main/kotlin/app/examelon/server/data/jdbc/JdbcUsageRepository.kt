package app.examelon.server.data.jdbc

import app.examelon.server.domain.limits.UsageRepository
import java.sql.Connection
import java.sql.Date
import java.sql.SQLException
import java.time.LocalDate
import javax.sql.DataSource

class JdbcUsageRepository(private val dataSource: DataSource) : UsageRepository {
    /**
     * An UPDATE with the limit in its WHERE is atomic in H2 and in Postgres, so two requests cannot both take the last slot.
     * The first start of a day has no row yet: INSERT it, and if another request inserted it in the meantime, UPDATE again.
     */
    override fun tryConsume(userId: String, metric: String, day: LocalDate, limit: Int): Int? = dataSource.connection.use { conn ->
        repeat(2) {
            if (increment(conn, userId, metric, day, limit)) return@use read(conn, userId, metric, day)
            if (read(conn, userId, metric, day) != null) return@use null // the row is there and at the limit
            try {
                if (insertFirst(conn, userId, metric, day, limit)) return@use 1
                return@use null // a limit of zero or less
            } catch (e: SQLException) {
                // Lost the race to create the row: the next round increments it.
            }
        }
        null
    }

    override fun refund(userId: String, metric: String, day: LocalDate) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("UPDATE usage_counters SET used = used - 1 WHERE user_id = ? AND metric = ? AND used_on = ? AND used > 0").use { st ->
                st.setString(1, userId); st.setString(2, metric); st.setDate(3, Date.valueOf(day))
                st.executeUpdate()
            }
        }
    }

    override fun counts(userId: String, day: LocalDate): Map<String, Int> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT metric, used FROM usage_counters WHERE user_id = ? AND used_on = ?").use { st ->
            st.setString(1, userId); st.setDate(2, Date.valueOf(day))
            st.executeQuery().use { rs -> buildMap { while (rs.next()) put(rs.getString(1), rs.getInt(2)) } }
        }
    }

    override fun purgeBefore(day: LocalDate) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM usage_counters WHERE used_on < ?").use { st ->
                st.setDate(1, Date.valueOf(day))
                st.executeUpdate()
            }
        }
    }

    private fun increment(conn: Connection, userId: String, metric: String, day: LocalDate, limit: Int): Boolean =
        conn.prepareStatement("UPDATE usage_counters SET used = used + 1 WHERE user_id = ? AND metric = ? AND used_on = ? AND used < ?").use { st ->
            st.setString(1, userId); st.setString(2, metric); st.setDate(3, Date.valueOf(day)); st.setInt(4, limit)
            st.executeUpdate() == 1
        }

    private fun insertFirst(conn: Connection, userId: String, metric: String, day: LocalDate, limit: Int): Boolean {
        if (limit < 1) return false
        conn.prepareStatement("INSERT INTO usage_counters (user_id, metric, used_on, used) VALUES (?, ?, ?, 1)").use { st ->
            st.setString(1, userId); st.setString(2, metric); st.setDate(3, Date.valueOf(day))
            st.executeUpdate()
        }
        return true
    }

    private fun read(conn: Connection, userId: String, metric: String, day: LocalDate): Int? =
        conn.prepareStatement("SELECT used FROM usage_counters WHERE user_id = ? AND metric = ? AND used_on = ?").use { st ->
            st.setString(1, userId); st.setString(2, metric); st.setDate(3, Date.valueOf(day))
            st.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else null }
        }
}
