package app.examelon.domain.listenrepeat

import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipListResponse
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions

/** Clips asked for at a time. Small on purpose: every batch is a request the server pays for. */
const val BATCH_SIZE = 10

/** What the Listen & repeat screens need from the server. A fake stands in for it in tests. */
interface ListenRepeatBackend {
    /** The audio URL of a clip: the CDN address the server gave, or the server's own endpoint. */
    fun audioUrl(clip: ClipSummary): String
    suspend fun filterOptions(): FilterOptions
    suspend fun clips(accents: Set<String> = emptySet(), lengths: Set<ClipLength> = emptySet(), seed: Long? = null, offset: Int = 0, limit: Int = BATCH_SIZE): ClipListResponse
    suspend fun attempt(clipId: String, wav: ByteArray): AttemptResponse
}
