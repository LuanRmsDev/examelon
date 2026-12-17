package app.examelon.server.domain.placement

import java.time.Instant
import kotlinx.serialization.Serializable

/** What the server handed out for one skill: the set, its CEFR level and the ids of the items that were shown. */
@Serializable
class IssuedPart(
    val skill: String,
    val level: String,
    val setId: String,
    val itemIds: List<String>,
    /** Mock tests: the exam task ([app.examelon.shared.exam.ExamTask.type]) the block was built for, which carries its rules. */
    val task: String? = null,
)

/** What is kept of one recorded speaking question until the test is sent: the recognizer's result and the two scores made from it. */
@Serializable
class SpokenAttempt(val attempt: app.examelon.shared.api.AttemptResponse, val pronunciation: Int, val fluency: Int, val notes: List<String> = emptyList())

/** A speaking question handed out: the clip and the CEFR level it stands for. */
@Serializable
class IssuedClip(val clipId: String, val level: String)

/** One speaking question of an open test; [result] is the scored attempt as JSON, null until the learner recorded it. */
class SpeakingSlot(val index: Int, val clipId: String, val level: String, val result: String?)

class StoredPlacementSession(val id: String, val userId: String, val createdAt: Instant, val parts: List<IssuedPart>)

/** What the placement test needs from storage. A session holds only what was asked, never an answer. */
interface PlacementRepository {
    fun create(session: StoredPlacementSession)

    /** The learner's own open session, newer than [notBefore]; null when there is none, it is not theirs, it was sent already or it is too old. */
    fun open(userId: String, id: String, notBefore: Instant): StoredPlacementSession?

    /** Marks the session as sent. True for exactly one caller, even when two send at once. */
    fun claim(userId: String, id: String, at: Instant): Boolean

    /** Deletes sessions (and their speaking questions) created before [before]. */
    fun purgeBefore(before: Instant)

    fun createSpeaking(sessionId: String, userId: String, clips: List<IssuedClip>)

    /** The speaking questions of the learner's own test, in order. */
    fun speaking(userId: String, sessionId: String): List<SpeakingSlot>

    /** Keeps the scored attempt for question [index]. True only the first time: a question is answered once. */
    fun recordSpeaking(userId: String, sessionId: String, index: Int, resultJson: String): Boolean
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

    override fun purgeBefore(before: Instant) {
        synchronized(sessions) {
            val old = sessions.filterValues { it.first.createdAt.isBefore(before) }.keys
            sessions.keys.removeAll(old)
            slots.keys.removeAll { it in old }
        }
    }

    private val slots = LinkedHashMap<String, Pair<String, MutableList<SpeakingSlot>>>()

    override fun createSpeaking(sessionId: String, userId: String, clips: List<IssuedClip>) {
        synchronized(sessions) { slots[sessionId] = userId to clips.mapIndexedTo(ArrayList()) { i, c -> SpeakingSlot(i, c.clipId, c.level, null) } }
    }

    override fun speaking(userId: String, sessionId: String) = synchronized(sessions) { slots[sessionId]?.takeIf { it.first == userId }?.second?.toList().orEmpty() }

    override fun recordSpeaking(userId: String, sessionId: String, index: Int, resultJson: String) = synchronized(sessions) {
        val entry = slots[sessionId]?.takeIf { it.first == userId } ?: return@synchronized false
        val slot = entry.second.getOrNull(index)
        if (slot == null || slot.result != null) false else { entry.second[index] = SpeakingSlot(index, slot.clipId, slot.level, resultJson); true }
    }
}
