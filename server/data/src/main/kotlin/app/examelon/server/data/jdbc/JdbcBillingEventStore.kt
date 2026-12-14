package app.examelon.server.data.jdbc

import app.examelon.server.domain.billing.BillingEventStore
import java.sql.SQLException
import java.sql.Timestamp
import java.time.Instant
import javax.sql.DataSource

class JdbcBillingEventStore(private val dataSource: DataSource) : BillingEventStore {
    override fun firstTime(eventId: String, at: Instant): Boolean = dataSource.connection.use { conn ->
        try {
            conn.prepareStatement("INSERT INTO billing_events (event_id, received_at) VALUES (?, ?)").use { st ->
                st.setString(1, eventId); st.setTimestamp(2, Timestamp.from(at))
                st.executeUpdate() == 1
            }
        } catch (e: SQLException) {
            // The primary key refused it: the event was applied before (or is being applied right now by a retry).
            if (e.sqlState?.startsWith("23") == true) false else throw e
        }
    }

    override fun purgeBefore(before: Instant) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM billing_events WHERE received_at < ?").use { st ->
                st.setTimestamp(1, Timestamp.from(before))
                st.executeUpdate()
            }
        }
    }

    override fun forget(eventId: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM billing_events WHERE event_id = ?").use { st ->
                st.setString(1, eventId)
                st.executeUpdate()
            }
        }
    }
}
