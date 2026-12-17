package app.examelon.server

import app.examelon.server.core.NotFound
import app.examelon.server.data.jdbc.Database
import app.examelon.server.data.jdbc.JdbcExerciseRepository
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseSkill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Sets kept for mock tests (they hold question types older apps cannot show) never reach Practice. */
class MockOnlySetsTest {
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null).also { Database.migrate(it) }
    private val repo = JdbcExerciseRepository(db)
    private val service = ExerciseService(repo, audioUrlOf = { "/audio/$it" })

    private fun save(id: String, topic: String, engine: ExerciseEngine) = repo.saveSet(StoredSet(
        id, ExerciseSkill.READING, "T", topic, "B1", listOf("det"), "Read.", "The bridge was closed because of repairs.", null,
        listOf(ItemFields("q1", engine, "Why?", key = AnswerKey(slots = listOf(listOf("because of repairs"))), explanation = "e")), "published",
    ))

    @Test
    fun practiceNeitherListsNorOpensAMockOnlySet() {
        save("det-ir-1", "det_interactive_reading", ExerciseEngine.HIGHLIGHT)
        save("reading-1", "academic_texts", ExerciseEngine.FILL_BLANKS)
        assertEquals(listOf("reading-1"), service.sets(ExerciseSkill.READING, null, null, null, 1, 0, 50).sets.map { it.id })
        assertEquals(listOf("academic_texts"), service.facets(ExerciseSkill.READING).topics.map { it.value })
        assertFailsWith<NotFound> { service.set("det-ir-1") }
        assertEquals("reading-1", service.set("reading-1").summary.id)
    }
}
