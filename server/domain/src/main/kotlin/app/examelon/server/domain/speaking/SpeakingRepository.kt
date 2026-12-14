package app.examelon.server.domain.speaking

import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingTask
import java.time.Instant

class StoredPrompt(
    val id: String,
    val task: SpeakingTask,
    val title: String,
    val text: String,
    val level: String,
    val exams: List<String>,
    val prepSeconds: Int,
    val responseSeconds: Int,
    val status: String,
    /** The answer key: never sent to a learner before they answer. Empty for tasks that have none. */
    val answers: List<String> = emptyList(),
)

class StoredSpeakingAttempt(
    val id: String,
    val promptId: String,
    val task: SpeakingTask,
    val title: String,
    val overall: Int,
    val level: String,
    val transcript: String,
    val createdAt: Instant,
)

/** What the speaking feature needs from storage. Prompts are content; attempts belong to a learner. */
interface SpeakingRepository {
    /** The ids of the published prompts, narrowed to [task] when given. Cheap, so a session can be ordered at random. */
    fun publishedIds(task: SpeakingTask?): List<String>

    /** The published prompts among [ids], in no particular order. Unknown or unpublished ids are left out. */
    fun publishedByIds(ids: Collection<String>): List<StoredPrompt>

    /** Every prompt whatever its status, for the dashboard. */
    fun allPrompts(): List<StoredPrompt>
    fun prompt(id: String): StoredPrompt?

    /** Inserts or updates by id. */
    fun savePrompt(p: StoredPrompt)

    /** Returns false when there is no such row. */
    fun setStatus(id: String, status: String): Boolean
    fun promptHasAttempts(id: String): Boolean

    /** How many attempts each prompt has, for the dashboard. Prompts nobody has tried are left out. */
    fun attemptCounts(): Map<String, Int>
    fun deletePrompt(id: String)

    fun saveAttempt(userId: String, feedback: SpeakingFeedback, at: Instant)

    /** The learner's own attempts, newest first. */
    fun attempts(userId: String, limit: Int): List<StoredSpeakingAttempt>

    /** The stored feedback of one of the learner's own attempts; null when it is not theirs or does not exist. */
    fun feedback(userId: String, attemptId: String): SpeakingFeedback?

    /** True when something was deleted. Only the owner's row can match. */
    fun deleteAttempt(userId: String, attemptId: String): Boolean
}
