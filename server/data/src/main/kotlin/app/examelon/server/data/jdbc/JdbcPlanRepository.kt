package app.examelon.server.data.jdbc

import app.examelon.server.domain.plan.PlanRepository
import app.examelon.server.domain.plan.StoredSubscription
import app.examelon.shared.api.PlanLimits
import java.sql.ResultSet
import java.sql.Timestamp
import javax.sql.DataSource

class JdbcPlanRepository(private val dataSource: DataSource) : PlanRepository {
    override fun subscription(userId: String): StoredSubscription? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM subscriptions WHERE user_id = ?").use { st ->
            st.setString(1, userId)
            st.executeQuery().use { rs -> if (rs.next()) row(rs) else null }
        }
    }

    override fun save(subscription: StoredSubscription) {
        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(
                "UPDATE subscriptions SET plan = ?, source = ?, status = ?, current_period_end = ?, note = ?, provider_event_at = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?",
            ).use { st ->
                bind(st, subscription)
                st.executeUpdate()
            }
            if (updated == 0) {
                conn.prepareStatement(
                    "INSERT INTO subscriptions (plan, source, status, current_period_end, note, provider_event_at, user_id) VALUES (?, ?, ?, ?, ?, ?, ?)",
                ).use { st ->
                    bind(st, subscription)
                    st.executeUpdate()
                }
            }
        }
    }

    override fun delete(userId: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("DELETE FROM subscriptions WHERE user_id = ?").use { st ->
            st.setString(1, userId)
            st.executeUpdate() > 0
        }
    }

    override fun recent(limit: Int): List<StoredSubscription> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $COLUMNS FROM subscriptions ORDER BY updated_at DESC, user_id LIMIT ?").use { st ->
            st.setInt(1, limit)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(row(rs)) } }
        }
    }

    override fun count(): Int = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT COUNT(*) FROM subscriptions").use { st -> st.executeQuery().use { rs -> rs.next(); rs.getInt(1) } }
    }

    override fun freeLimits(): PlanLimits? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT tests_per_day, practice_per_day, placement_tests FROM plan_settings WHERE plan = 'free'").use { st ->
            st.executeQuery().use { rs ->
                if (!rs.next()) null else PlanLimits(rs.nullableInt("tests_per_day"), rs.nullableInt("practice_per_day"), rs.nullableInt("placement_tests"))
            }
        }
    }

    override fun saveFreeLimits(limits: PlanLimits, by: String) {
        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(
                "UPDATE plan_settings SET tests_per_day = ?, practice_per_day = ?, placement_tests = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP WHERE plan = 'free'",
            ).use { st -> bindLimits(st, limits, by); st.executeUpdate() }
            if (updated == 0) {
                conn.prepareStatement(
                    "INSERT INTO plan_settings (tests_per_day, practice_per_day, placement_tests, updated_by, plan) VALUES (?, ?, ?, ?, 'free')",
                ).use { st -> bindLimits(st, limits, by); st.executeUpdate() }
            }
        }
    }

    private fun bindLimits(st: java.sql.PreparedStatement, limits: PlanLimits, by: String) {
        listOf(limits.testsPerDay, limits.practicePerDay, limits.placementTests).forEachIndexed { i, v ->
            if (v == null) st.setNull(i + 1, java.sql.Types.INTEGER) else st.setInt(i + 1, v)
        }
        st.setString(4, by)
    }

    private fun ResultSet.nullableInt(column: String): Int? = getInt(column).takeUnless { wasNull() }

    private fun bind(st: java.sql.PreparedStatement, s: StoredSubscription) {
        st.setString(1, s.plan)
        st.setString(2, s.source)
        st.setString(3, s.status)
        st.setTimestamp(4, s.currentPeriodEnd?.let { Timestamp.from(it) })
        st.setString(5, s.note)
        st.setTimestamp(6, s.providerEventAt?.let { Timestamp.from(it) })
        st.setString(7, s.userId)
    }

    private fun row(rs: ResultSet) = StoredSubscription(
        userId = rs.getString("user_id"),
        plan = rs.getString("plan"),
        source = rs.getString("source"),
        status = rs.getString("status"),
        currentPeriodEnd = rs.getTimestamp("current_period_end")?.toInstant(),
        note = rs.getString("note"),
        updatedAt = rs.getTimestamp("updated_at").toInstant(),
        providerEventAt = rs.getTimestamp("provider_event_at")?.toInstant(),
    )

    private companion object {
        const val COLUMNS = "user_id, plan, source, status, current_period_end, note, updated_at, provider_event_at"
    }
}
