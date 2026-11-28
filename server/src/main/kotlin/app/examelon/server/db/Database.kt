package app.examelon.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import javax.sql.DataSource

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
    }
}
