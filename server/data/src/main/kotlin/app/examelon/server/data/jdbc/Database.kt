package app.examelon.server.data.jdbc

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.SQLException
import javax.sql.DataSource
import org.flywaydb.core.Flyway
import org.slf4j.LoggerFactory

/**
 * The server's connection to the Supabase Postgres database.
 *
 * Settings: `DATABASE_URL` (`jdbc:postgresql://<host>:5432/postgres?sslmode=require`), `DATABASE_USER` and
 * `DATABASE_PASSWORD`. Use the direct connection or the session pooler (port 5432). The transaction pooler
 * (port 6543) does not support the locks Flyway takes.
 */
object Database {
    /** Null when `DATABASE_URL` is not set (local development without a database). */
    fun fromEnv(): HikariDataSource? {
        fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
        val url = env("DATABASE_URL") ?: return null
        return dataSource(url, env("DATABASE_USER"), env("DATABASE_PASSWORD"))
    }

    fun dataSource(url: String, user: String?, password: String?): HikariDataSource =
        HikariDataSource(
            HikariConfig().apply {
                jdbcUrl = url
                username = user
                this.password = password
                maximumPoolSize = 5
            },
        )

    /** Applies the schema migrations in `resources/db`. PostgreSQL gets the extra scripts in `db/migration-postgres`. */
    fun migrate(dataSource: DataSource) {
        val postgres = dataSource.connection.use { it.metaData.databaseProductName.equals("PostgreSQL", ignoreCase = true) }
        val locations = if (postgres) arrayOf("classpath:db/migration", "classpath:db/migration-postgres") else arrayOf("classpath:db/migration")
        Flyway.configure().dataSource(dataSource).locations(*locations).load().migrate()
        if (postgres) closeHistoryTable(dataSource)
    }

    /**
     * Supabase exposes every table in `public` to the publishable key that ships in the apps, and Flyway keeps its history
     * there: close it like the others (row level security on, no policies; Flyway connects as the owner, which bypasses it).
     *
     * This cannot be a migration: Flyway holds the history table open while it migrates, so altering it from inside a
     * migration waits on Flyway's own lock until the statement times out and the server never starts. Here, after Flyway
     * has let go, it is instant. Running it again is harmless. A failure is logged, not fatal: the API is not worth
     * taking down for it, but the Security Advisor in Supabase should be checked if the line below ever appears.
     */
    private fun closeHistoryTable(dataSource: DataSource) {
        try {
            dataSource.connection.use { it.createStatement().use { s -> s.execute("ALTER TABLE IF EXISTS public.flyway_schema_history ENABLE ROW LEVEL SECURITY") } }
        } catch (e: SQLException) {
            LoggerFactory.getLogger(Database::class.java).error("Could not enable row level security on flyway_schema_history", e)
        }
    }
}
