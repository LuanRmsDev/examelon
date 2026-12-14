package app.examelon.server.domain.exercises

import app.examelon.shared.api.ExerciseSkill
import java.time.Instant

class StoredSet(
    val id: String,
    val skill: ExerciseSkill,
    val title: String,
    val topic: String,
    val level: String,
    val exams: List<String>,
    val instructions: String,
    val passage: String?,
    val timeLimitSec: Int?,
    val items: List<ItemFields>,
    val status: String,
)

/** A set without its items, for lists. */
class SetRow(
    val id: String,
    val skill: ExerciseSkill,
    val title: String,
    val topic: String,
    val level: String,
    val exams: List<String>,
    val hasPassage: Boolean,
    val timeLimitSec: Int?,
    val itemCount: Int,
    val status: String,
)

class StoredExerciseAttempt(
    val id: String,
    val setId: String,
    val title: String,
    val skill: ExerciseSkill,
    val earned: Double,
    val max: Double,
    val finishedAt: Instant,
)

/** What the exercises need from storage. Sets are content; attempts belong to a learner. */
interface ExerciseRepository {
    /** The published sets without items, for one skill, in id order. */
    fun publishedRows(skill: ExerciseSkill): List<SetRow>

    /** The published sets without items of several skills, in one read (the database is remote, so each read costs time). */
    fun publishedRows(skills: List<ExerciseSkill>): List<SetRow> = skills.flatMap(::publishedRows)

    /** Several sets with their items, in one read. Ids that do not exist are left out; the order is not promised. */
    fun sets(ids: List<String>): List<StoredSet> = ids.mapNotNull(::set)

    /** Every set whatever its status, without items, for the dashboard. */
    fun allRows(): List<SetRow>
    fun set(id: String): StoredSet?

    /** Inserts or updates by id. */
    fun saveSet(s: StoredSet)
    fun setStatus(id: String, status: String): Boolean
    fun setHasAttempts(id: String): Boolean
    fun attemptCounts(): Map<String, Int>
    fun deleteSet(id: String)

    fun saveAttempt(id: String, userId: String, setId: String, mode: String, earned: Double, max: Double, durationSec: Int, answersJson: String, at: Instant)

    /** The learner's own attempts, newest first. */
    fun attempts(userId: String, limit: Int): List<StoredExerciseAttempt>
}
