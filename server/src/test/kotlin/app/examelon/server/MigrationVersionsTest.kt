package app.examelon.server

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MigrationVersionsTest {
    private val root = File("data/src/main/resources/db")

    private fun versions(folder: String): List<Int> =
        File(root, folder).listFiles { f -> f.extension == "sql" }!!.map { it.name.substringBefore("__").removePrefix("V").toInt() }

    /**
     * PostgreSQL runs `migration` and `migration-postgres` as one list, so a version used in both folders stops Flyway and the server
     * does not start. H2 (the tests) only reads `migration`, so nothing else catches it before a deploy.
     */
    @Test
    fun eachMigrationVersionIsUsedOnceAcrossBothFolders() {
        val all = versions("migration") + versions("migration-postgres")
        val twice = all.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertEquals(emptySet(), twice, "used more than once: $twice")
        assertTrue(all.isNotEmpty())
    }
}
