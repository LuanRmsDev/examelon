package app.examelon.server.placement

import kotlinx.serialization.Serializable
import java.time.Instant

/** What the server handed out for one skill: the set, its CEFR level and the ids of the items that were shown. */
@Serializable
class IssuedPart(val skill: String, val level: String, val setId: String, val itemIds: List<String>)

class StoredPlacementSession(val id: String, val userId: String, val createdAt: Instant, val parts: List<IssuedPart>)

/** What the placement test needs from storage. A session holds only what was asked, never an answer. */
interface PlacementRepository {
    fun create(session: StoredPlacementSession)

    /** The learner's own open session, newer than [notBefore]; null when there is none, it is not theirs, it was sent already or it is too old. */
    fun open(userId: String, id: String, notBefore: Instant): StoredPlacementSession?

    /** Marks the session as sent. True for exactly one caller, even when two send at once. */
    fun claim(userId: String, id: String, at: Instant): Boolean

    /** Deletes sessions created before [before]. */
    fun purgeBefore(before: Instant)
}

/** Sessions in memory: for the server without a database (local development) and for tests. */
class InMemoryPlacementRepository : PlacementRepository {
    private val sessions = LinkedHashMap<String, Pair<StoredPlacementSession, Boolean>>()

    override fun create(session: StoredPlacementSession) { synchronized(sessions) { sessions[session.id] = session to false } }

    override fun open(userId: String, id: String, notBefore: Instant) = synchronized(sessions) {
        sessions[id]?.takeIf { (s, sent) -> s.userId == userId && !sent && !s.createdAt.isBefore(notBefore) }?.first
    }

    override fun claim(userId: String, id: String, at: Instant) = synchronized(sessions) {
        val entry = sessions[id]
        if (entry == null || entry.first.userId != userId || entry.second) false else { sessions[id] = entry.first to true; true }
    }

    override fun purgeBefore(before: Instant) { synchronized(sessions) { sessions.values.removeAll { it.first.createdAt.isBefore(before) } } }
}
