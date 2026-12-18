package app.examelon.server

import app.examelon.server.data.jdbc.Database
import java.sql.Connection
import kotlin.test.Test
import kotlin.test.assertEquals
import org.flywaydb.core.Flyway

/** V38 removes the exam with the code `det`: its learners' results, target and open tests, and its own content (see the migration). */
class RemoveExamMigrationTest {
    private val db = Database.dataSource("jdbc:h2:mem:${java.util.UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1", null, null)

    private fun Connection.run(vararg sql: String) = createStatement().use { st -> sql.forEach(st::execute) }
    private fun Connection.ids(sql: String): List<String> =
        createStatement().use { st -> st.executeQuery(sql).use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } } }

    @Test
    fun removesTheExamsLearnerDataAndOwnContentAndKeepsTheRest() {
        Flyway.configure().dataSource(db).locations("classpath:db/migration").target("37").load().migrate()
        db.connection.use { c ->
            c.run(
                "INSERT INTO learner_profiles (user_id, native_language, goals, target_exam, daily_minutes, birth_year) VALUES ('u1', 'pt', 'exam', 'det', 20, 1990), ('u2', 'pt', 'exam', 'toefl_ibt', 20, 1990)",
                // u1: a placement, then the removed exam's test, then the snapshot it caused. u2: another exam only.
                "INSERT INTO test_results (id, user_id, kind, taken_at, overall_cefr, overall_score, skills, exam) VALUES " +
                    "('r0', 'u1', 'placement', TIMESTAMP '2026-12-01 10:00:00', 'B1', 50, '[]', NULL), " +
                    "('r1', 'u1', 'mock', TIMESTAMP '2026-12-17 10:00:00', 'B2', 65, '[]', 'det'), " +
                    "('r2', 'u2', 'mock', TIMESTAMP '2026-12-17 10:00:00', 'B2', 65, '[]', 'toefl_ibt')",
                "INSERT INTO test_reviews (result_id, user_id, created_at, questions) VALUES ('r1', 'u1', TIMESTAMP '2026-12-17 10:00:00', '[]'), ('r2', 'u2', TIMESTAMP '2026-12-17 10:00:00', '[]')",
                "INSERT INTO level_snapshots (id, user_id, changed_at, overall_cefr, overall_score, skills) VALUES " +
                    "('s0', 'u1', TIMESTAMP '2026-12-01 10:00:00', 'B1', 50, '[]'), ('s1', 'u1', TIMESTAMP '2026-12-17 10:00:00', 'B2', 65, '[]'), " +
                    "('s2', 'u2', TIMESTAMP '2026-12-17 10:00:00', 'B2', 65, '[]')",
                "INSERT INTO mock_sessions (id, user_id, exam, created_at, state) VALUES ('m1', 'u1', 'det', CURRENT_TIMESTAMP, '{}'), ('m2', 'u2', 'toefl_ibt', CURRENT_TIMESTAMP, '{}')",
                "INSERT INTO exercise_sets (id, skill, title, topic, level, items, item_count) VALUES " +
                    "('old-1', 'vocabulary', 'T', 'det_read_and_select', 'A2', '[]', 1), ('old-2', 'vocabulary', 'T', 'det_read_and_select', 'A2', '[]', 1), " +
                    "('rfw-1', 'vocabulary', 'T', 'real_or_fake_words', 'A2', '[]', 1)",
                "INSERT INTO exercise_attempts (id, user_id, set_id, mode, earned, max_score) VALUES ('a1', 'u2', 'old-2', 'practice', 1, 1)",
                "INSERT INTO listening_passages (id, task_type, title, accent, cefr_level, transcript, audio_key, duration_ms) VALUES " +
                    "('old-sc', 'det_scenario', 'T', 'US', 'B1', '[]', 'k', 1000), ('scn-1', 'conversation_scenario', 'T', 'US', 'B1', '[]', 'k', 1000)",
                "INSERT INTO listening_questions (id, passage_id, ord, engine, prompt, answer_key) VALUES ('old-sc-1', 'old-sc', 0, 'MULTIPLE_CHOICE', 'Q', '{}'), ('scn-1-1', 'scn-1', 0, 'MULTIPLE_CHOICE', 'Q', '{}')",
                "INSERT INTO listening_tests (id, exam, title, kind, parts) VALUES ('det-listening-sample-1', 'det', 'Old title', 'mini', '[]'), ('t-other', 'toeic_lr', 'Other', 'mini', '[]')",
            )
        }
        Database.migrate(db)
        db.connection.use { c ->
            assertEquals(listOf("u1:none", "u2:toefl_ibt"), c.ids("SELECT user_id || ':' || target_exam FROM learner_profiles ORDER BY user_id"))
            assertEquals(listOf("r0", "r2"), c.ids("SELECT id FROM test_results ORDER BY id"))
            assertEquals(listOf("r2"), c.ids("SELECT result_id FROM test_reviews"))
            assertEquals(listOf("s0", "s2"), c.ids("SELECT id FROM level_snapshots ORDER BY id"), "the level goes back to the one before")
            assertEquals(listOf("m2"), c.ids("SELECT id FROM mock_sessions"))
            assertEquals(listOf("old-2:retired", "rfw-1:draft"), c.ids("SELECT id || ':' || status FROM exercise_sets ORDER BY id"), "a practised set is retired, not deleted")
            assertEquals(listOf("scn-1"), c.ids("SELECT id FROM listening_passages"))
            assertEquals(listOf("scn-1-1"), c.ids("SELECT id FROM listening_questions"))
            assertEquals(
                listOf("det-listening-sample-1:pte_academic:Write from dictation, sample", "t-other:toeic_lr:Other"),
                c.ids("SELECT id || ':' || exam || ':' || title FROM listening_tests ORDER BY id"),
            )
        }
    }
}
