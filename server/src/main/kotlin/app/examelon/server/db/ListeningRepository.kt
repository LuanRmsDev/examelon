package app.examelon.server.db

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.TranscriptSegment
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.sql.ResultSet
import java.util.UUID
import javax.sql.DataSource

class StoredPassage(
    val id: String,
    val taskType: String,
    val title: String,
    val accent: String,
    val cefrLevel: String,
    val topics: List<String>,
    val transcript: List<TranscriptSegment>,
    val audioKey: String,
    val durationMs: Int,
    val status: String,
)

class StoredQuestion(
    val id: String,
    val passageId: String,
    val order: Int,
    val engine: ListeningEngine,
    val prompt: String,
    val options: List<ChoiceOption>,
    val slotLabels: List<String>,
    val selectCount: Int,
    val key: AnswerKey,
    val explanation: String,
    val evidence: Evidence?,
    val maxScore: Int,
)

@Serializable
class StoredPart(val passageId: String, val title: String, val instructions: String = "", val replayLimit: Int? = null)

class StoredTest(
    val id: String,
    val exam: String,
    val title: String,
    val kind: String,
    val timeLimitSec: Int?,
    val formatVersion: String?,
    val parts: List<StoredPart>,
    val status: String,
)

class AnswerRecord(val questionId: String, val answer: List<String>, val earned: Double, val max: Double)

interface ListeningRepository {
    fun publishedTests(exams: Collection<String> = emptyList()): List<StoredTest>

    /** Every test and every recording whatever its status, for the dashboard. */
    fun allTests(): List<StoredTest>
    fun allPassages(): List<StoredPassage>

    /** Returns false when there is no such row. */
    fun setTestStatus(id: String, status: String): Boolean
    fun setPassageStatus(id: String, status: String): Boolean
    fun test(id: String): StoredTest?
    fun passages(ids: Collection<String>): List<StoredPassage>
    fun questionsOf(passageIds: Collection<String>): List<StoredQuestion>
    fun question(id: String): StoredQuestion?
    fun passage(id: String): StoredPassage?

    /** Inserts or updates by id. */
    fun savePassage(p: StoredPassage)
    fun saveQuestion(q: StoredQuestion)
    fun saveTest(t: StoredTest)

    /** The ids among [ids] that a learner has already answered; those rows must stay. */
    fun answeredQuestions(ids: Collection<String>): Set<String>
    fun testHasAttempts(id: String): Boolean
    fun deleteQuestion(id: String)
    fun deletePassage(id: String)
    fun deleteTest(id: String)

    /** Stores a finished attempt with its answers and returns its id. */
    fun saveAttempt(userId: String, testId: String, mode: String, replaysUsed: Int, durationSec: Int, answers: List<AnswerRecord>): String
}

class JdbcListeningRepository(private val dataSource: DataSource) : ListeningRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val strings = ListSerializer(String.serializer())

    override fun publishedTests(exams: Collection<String>): List<StoredTest> = dataSource.connection.use { conn ->
        val sql = "SELECT $TEST_COLUMNS FROM listening_tests WHERE status = 'published'" +
            (if (exams.isNotEmpty()) " AND exam IN (${exams.joinToString { "?" }})" else "") + " ORDER BY exam, kind DESC, id"
        conn.prepareStatement(sql).use { st ->
            exams.forEachIndexed { i, e -> st.setString(i + 1, e) }
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(test(rs)) } }
        }
    }

    override fun allTests(): List<StoredTest> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $TEST_COLUMNS FROM listening_tests ORDER BY exam, kind DESC, id").use { st ->
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(test(rs)) } }
        }
    }

    override fun allPassages(): List<StoredPassage> = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $PASSAGE_COLUMNS FROM listening_passages ORDER BY id").use { st ->
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(passage(rs)) } }
        }
    }

    override fun setTestStatus(id: String, status: String) = setStatus("listening_tests", id, status)
    override fun setPassageStatus(id: String, status: String) = setStatus("listening_passages", id, status)

    private fun setStatus(table: String, id: String, status: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("UPDATE $table SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?").use { st ->
            st.setString(1, status); st.setString(2, id)
            st.executeUpdate() > 0
        }
    }

    override fun test(id: String): StoredTest? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $TEST_COLUMNS FROM listening_tests WHERE id = ?").use { st ->
            st.setString(1, id)
            st.executeQuery().use { rs -> if (rs.next()) test(rs) else null }
        }
    }

    override fun passages(ids: Collection<String>): List<StoredPassage> {
        if (ids.isEmpty()) return emptyList()
        return dataSource.connection.use { conn ->
            conn.prepareStatement("SELECT $PASSAGE_COLUMNS FROM listening_passages WHERE id IN (${ids.joinToString { "?" }})").use { st ->
                ids.forEachIndexed { i, id -> st.setString(i + 1, id) }
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(passage(rs)) } }
            }
        }
    }

    override fun passage(id: String): StoredPassage? = passages(listOf(id)).firstOrNull()

    override fun questionsOf(passageIds: Collection<String>): List<StoredQuestion> {
        if (passageIds.isEmpty()) return emptyList()
        return dataSource.connection.use { conn ->
            conn.prepareStatement(
                "SELECT $QUESTION_COLUMNS FROM listening_questions WHERE passage_id IN (${passageIds.joinToString { "?" }}) ORDER BY passage_id, ord",
            ).use { st ->
                passageIds.forEachIndexed { i, id -> st.setString(i + 1, id) }
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(question(rs)) } }
            }
        }
    }

    override fun question(id: String): StoredQuestion? = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT $QUESTION_COLUMNS FROM listening_questions WHERE id = ?").use { st ->
            st.setString(1, id)
            st.executeQuery().use { rs -> if (rs.next()) question(rs) else null }
        }
    }

    override fun savePassage(p: StoredPassage) = upsert(
        "listening_passages", p.id,
        mapOf(
            "task_type" to p.taskType, "title" to p.title, "accent" to p.accent, "cefr_level" to p.cefrLevel,
            "topics" to json.encodeToString(strings, p.topics),
            "transcript" to json.encodeToString(ListSerializer(TranscriptSegment.serializer()), p.transcript),
            "audio_key" to p.audioKey, "duration_ms" to p.durationMs, "status" to p.status,
        ),
    )

    override fun saveQuestion(q: StoredQuestion) = upsert(
        "listening_questions", q.id,
        mapOf(
            "passage_id" to q.passageId, "ord" to q.order, "engine" to q.engine.name, "prompt" to q.prompt,
            "options" to json.encodeToString(ListSerializer(ChoiceOption.serializer()), q.options),
            "slot_labels" to json.encodeToString(strings, q.slotLabels), "select_count" to q.selectCount,
            "answer_key" to json.encodeToString(AnswerKey.serializer(), q.key), "explanation" to q.explanation,
            "evidence" to q.evidence?.let { json.encodeToString(Evidence.serializer(), it) }, "max_score" to q.maxScore,
        ),
        touch = false,
    )

    override fun saveTest(t: StoredTest) = upsert(
        "listening_tests", t.id,
        mapOf(
            "exam" to t.exam, "title" to t.title, "kind" to t.kind, "time_limit_sec" to t.timeLimitSec,
            "format_version" to t.formatVersion, "parts" to json.encodeToString(ListSerializer(StoredPart.serializer()), t.parts),
            "status" to t.status,
        ),
    )

    override fun answeredQuestions(ids: Collection<String>): Set<String> {
        if (ids.isEmpty()) return emptySet()
        return dataSource.connection.use { conn ->
            conn.prepareStatement("SELECT DISTINCT question_id FROM listening_answers WHERE question_id IN (${ids.joinToString { "?" }})").use { st ->
                ids.forEachIndexed { i, id -> st.setString(i + 1, id) }
                st.executeQuery().use { rs -> buildSet { while (rs.next()) add(rs.getString(1)) } }
            }
        }
    }

    override fun testHasAttempts(id: String): Boolean = dataSource.connection.use { conn ->
        conn.prepareStatement("SELECT 1 FROM listening_attempts WHERE test_id = ? LIMIT 1").use { st ->
            st.setString(1, id); st.executeQuery().use { it.next() }
        }
    }

    override fun deleteQuestion(id: String) = deleteById("listening_questions", id)
    override fun deletePassage(id: String) = deleteById("listening_passages", id)
    override fun deleteTest(id: String) = deleteById("listening_tests", id)

    private fun deleteById(table: String, id: String) {
        dataSource.connection.use { conn ->
            conn.prepareStatement("DELETE FROM $table WHERE id = ?").use { st -> st.setString(1, id); st.executeUpdate() }
        }
    }

    override fun saveAttempt(
        userId: String, testId: String, mode: String, replaysUsed: Int, durationSec: Int, answers: List<AnswerRecord>,
    ): String {
        val id = UUID.randomUUID().toString()
        dataSource.connection.use { conn ->
            conn.autoCommit = false
            try {
                conn.prepareStatement(
                    """INSERT INTO listening_attempts (id, user_id, test_id, mode, earned, max_score, replays_used, duration_sec)
                       VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                ).use { st ->
                    st.setString(1, id); st.setString(2, userId); st.setString(3, testId); st.setString(4, mode)
                    st.setDouble(5, answers.sumOf { it.earned }); st.setDouble(6, answers.sumOf { it.max })
                    st.setInt(7, replaysUsed); st.setInt(8, durationSec)
                    st.executeUpdate()
                }
                conn.prepareStatement("INSERT INTO listening_answers (attempt_id, question_id, answer, earned, max_score) VALUES (?, ?, ?, ?, ?)").use { st ->
                    for (a in answers) {
                        st.setString(1, id); st.setString(2, a.questionId); st.setString(3, json.encodeToString(strings, a.answer))
                        st.setDouble(4, a.earned); st.setDouble(5, a.max)
                        st.addBatch()
                    }
                    st.executeBatch()
                }
                conn.commit()
            } catch (e: Throwable) {
                conn.rollback()
                throw e
            }
        }
        return id
    }

    /** Updates the row, or inserts it when the id is new. Table and column names come from this file, never from a request. */
    private fun upsert(table: String, id: String, columns: Map<String, Any?>, touch: Boolean = true) {
        dataSource.connection.use { conn ->
            val names = columns.keys.toList()
            val values = names.map { columns[it] } + id
            val set = names.joinToString { "$it = ?" } + if (touch) ", updated_at = CURRENT_TIMESTAMP" else ""
            val updated = conn.prepareStatement("UPDATE $table SET $set WHERE id = ?")
                .use { st -> bind(st, values); st.executeUpdate() }
            if (updated == 0) {
                conn.prepareStatement("INSERT INTO $table (${names.joinToString()}, id) VALUES (${values.joinToString { "?" }})")
                    .use { st -> bind(st, values); st.executeUpdate() }
            }
        }
    }

    private fun bind(st: java.sql.PreparedStatement, values: List<Any?>) {
        values.forEachIndexed { i, v ->
            when (v) {
                null -> st.setNull(i + 1, java.sql.Types.NULL)
                is Int -> st.setInt(i + 1, v)
                else -> st.setString(i + 1, v.toString())
            }
        }
    }

    private fun test(rs: ResultSet) = StoredTest(
        id = rs.getString(1), exam = rs.getString(2), title = rs.getString(3), kind = rs.getString(4),
        timeLimitSec = rs.getInt(5).takeIf { !rs.wasNull() }, formatVersion = rs.getString(6),
        parts = json.decodeFromString(ListSerializer(StoredPart.serializer()), rs.getString(7)), status = rs.getString(8),
    )

    private fun passage(rs: ResultSet) = StoredPassage(
        id = rs.getString(1), taskType = rs.getString(2), title = rs.getString(3), accent = rs.getString(4),
        cefrLevel = rs.getString(5), topics = json.decodeFromString(strings, rs.getString(6)),
        transcript = json.decodeFromString(ListSerializer(TranscriptSegment.serializer()), rs.getString(7)),
        audioKey = rs.getString(8), durationMs = rs.getInt(9), status = rs.getString(10),
    )

    private fun question(rs: ResultSet) = StoredQuestion(
        id = rs.getString(1), passageId = rs.getString(2), order = rs.getInt(3),
        engine = ListeningEngine.valueOf(rs.getString(4)), prompt = rs.getString(5),
        options = json.decodeFromString(ListSerializer(ChoiceOption.serializer()), rs.getString(6)),
        slotLabels = json.decodeFromString(strings, rs.getString(7)), selectCount = rs.getInt(8),
        key = json.decodeFromString(AnswerKey.serializer(), rs.getString(9)), explanation = rs.getString(10),
        evidence = rs.getString(11)?.let { json.decodeFromString(Evidence.serializer(), it) }, maxScore = rs.getInt(12),
    )

    private companion object {
        const val TEST_COLUMNS = "id, exam, title, kind, time_limit_sec, format_version, parts, status"
        const val PASSAGE_COLUMNS = "id, task_type, title, accent, cefr_level, topics, transcript, audio_key, duration_ms, status"
        const val QUESTION_COLUMNS =
            "id, passage_id, ord, engine, prompt, options, slot_labels, select_count, answer_key, explanation, evidence, max_score"
    }
}
