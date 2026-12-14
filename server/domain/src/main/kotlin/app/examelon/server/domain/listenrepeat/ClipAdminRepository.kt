package app.examelon.server.domain.listenrepeat

import java.time.Instant

data class ClipRow(
    val id: String,
    val exercise: String,
    val text: String,
    val accent: String,
    val length: String,
    val wordCount: Int,
    val durationMs: Int,
    val audioKey: String,
    val source: String,
    val sourceClip: String,
    val license: String,
    val active: Boolean,
    val checksum: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val updatedBy: String?,
    val voice: String = "human",
)

enum class ClipSort(val column: String) {
    ID("id"), TEXT("text"), ACCENT("accent"), DURATION("duration_ms"), WORDS("word_count"), UPDATED("updated_at")
}

data class ClipQuery(
    val text: String? = null,
    val accent: String? = null,
    val length: String? = null,
    val active: Boolean? = null,
    val sort: ClipSort = ClipSort.ID,
    val descending: Boolean = false,
    val page: Int = 1,
    val pageSize: Int = 25,
)

data class Page<T>(val items: List<T>, val total: Int, val page: Int, val pageSize: Int)

data class Count(val name: String, val count: Int)

data class ClipStats(
    val total: Int,
    val active: Int,
    val byAccent: List<Count>,
    val byLength: List<Count>,
    val byLicense: List<Count>,
    val avgDurationMs: Int?,
    val lastUpdated: Instant?,
)

/** What the admin dashboard needs from the `clips` table. Every statement is parameterized. */
interface ClipAdminRepository {
    fun list(exercise: String, query: ClipQuery): Page<ClipRow>
    fun get(id: String): ClipRow?
    fun all(exercise: String): List<ClipRow>
    fun insert(row: ClipRow)
    fun updateDetails(id: String, text: String, accent: String, length: String, wordCount: Int, license: String, source: String, voice: String, by: String): Boolean
    fun replaceAudio(id: String, audioKey: String, durationMs: Int, checksum: String, by: String): Boolean
    fun setActive(ids: List<String>, active: Boolean, by: String): Int
    fun delete(id: String): Boolean
    fun stats(exercise: String): ClipStats
    fun ping(): Boolean
    fun schemaVersion(): String?
}
