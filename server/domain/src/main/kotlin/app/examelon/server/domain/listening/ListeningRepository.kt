package app.examelon.server.domain.listening

import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.Evidence
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.TranscriptSegment
import kotlinx.serialization.Serializable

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
    /** Object key of the picture this recording is about, with its alt text; null when it has none. */
    val imageKey: String? = null,
    val imageAlt: String? = null,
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
    /**
     * Removes the stored practice attempts of a test, or the stored answers to these questions. The server has not stored
     * either since attempts were switched off (`recordAttempts`); this clears older rows so retired content can be deleted.
     */
    fun deleteAttemptsOfTest(id: String)
    fun deleteAnswersTo(questionIds: Collection<String>)
    fun deleteQuestion(id: String)
    fun deletePassage(id: String)
    fun deleteTest(id: String)

    /** Stores a finished attempt with its answers and returns its id. */
    fun saveAttempt(userId: String, testId: String, mode: String, replaysUsed: Int, durationSec: Int, answers: List<AnswerRecord>): String
}
