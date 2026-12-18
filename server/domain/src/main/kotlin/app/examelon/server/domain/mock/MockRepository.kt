package app.examelon.server.domain.mock

import app.examelon.server.domain.placement.IssuedPart
import app.examelon.shared.api.ReviewQuestion
import java.time.Instant
import kotlinx.serialization.Serializable

/**
 * One scored item, kept as plain data until the test ends: the skill it counts for, its CEFR level and the points. An integrated
 * question is kept twice, once per skill; the second copy is [extra], so the question is counted once in the totals.
 */
@Serializable
class ScoredItem(val skill: String, val level: String, val earned: Double, val max: Double, val extra: Boolean = false)

/**
 * One speaking question of a speaking section and its scored result once recorded: a clip to repeat (`repeat`), a published prompt
 * (`interview`, whatever its task), a photo to describe (`photo`, [ref] is the picture's recording) or a recording to answer (`listen`,
 * [ref] is the recording: a lecture, a discussion, a spoken question). [seconds] and [prepSeconds] are the exam's times (0: the service's
 * defaults); [task] is the speaking task the answer is scored as, when the exam names one; [type] is the exam task it was built for.
 */
@Serializable
class SpeakSlot(
    val kind: String,
    val ref: String,
    val level: String,
    val result: String? = null,
    val seconds: Int = 0,
    val prepSeconds: Int = 0,
    val task: String? = null,
    val type: String? = null,
) {
    fun withResult(json: String) = SpeakSlot(kind, ref, level, json, seconds, prepSeconds, task, type)
}

/** Everything the server remembers about one section of an open test. Never an answer: what was asked, and how it scored. */
@Serializable
data class SectionState(
    /** The stage in progress (1, or 2 in an adaptive section); 0 before the section is started. */
    val stage: Int = 0,
    val startedAt: String? = null,
    val endsAt: String? = null,
    val done: Boolean = false,
    /** What the current stage handed out; answers are accepted only for these. */
    val parts: List<IssuedPart> = emptyList(),
    val scored: List<ScoredItem> = emptyList(),
    val review: List<ReviewQuestion> = emptyList(),
    val speaking: List<SpeakSlot> = emptyList(),
    /** How the first stage of an adaptive section went, 0 to 1: it picks the second stage. */
    val firstStage: Double? = null,
    /** Choices already marked one by one ([app.examelon.shared.api.PlacementPart.feedback]), by `part/itemId`: they cannot change. */
    val checked: Map<String, List<String>> = emptyMap(),
)

@Serializable
data class MockState(val sections: List<SectionState>)

class StoredMock(val id: String, val userId: String, val exam: String, val createdAt: Instant, val state: MockState)

/** What the mock tests need from storage: one document per test, written by the learner's own calls only. */
interface MockRepository {
    fun create(mock: StoredMock)

    /** The learner's own open test, newer than [notBefore]; null when there is none, it is not theirs, it was finished or it is too old. */
    fun open(userId: String, id: String, notBefore: Instant): StoredMock?

    fun save(userId: String, id: String, state: MockState)

    /** Marks the test finished. True for exactly one caller, even when two finish at once. */
    fun claim(userId: String, id: String, at: Instant): Boolean

    fun purgeBefore(before: Instant)
}

/** Tests in memory: for the server without a database and for tests. */
class InMemoryMockRepository : MockRepository {
    private val tests = LinkedHashMap<String, Pair<StoredMock, Boolean>>()

    override fun create(mock: StoredMock) { synchronized(tests) { tests[mock.id] = mock to false } }

    override fun open(userId: String, id: String, notBefore: Instant) = synchronized(tests) {
        tests[id]?.takeIf { (m, finished) -> m.userId == userId && !finished && !m.createdAt.isBefore(notBefore) }?.first
    }

    override fun save(userId: String, id: String, state: MockState) {
        synchronized(tests) {
            val (m, finished) = tests[id] ?: return
            if (m.userId == userId) tests[id] = StoredMock(m.id, m.userId, m.exam, m.createdAt, state) to finished
        }
    }

    override fun claim(userId: String, id: String, at: Instant) = synchronized(tests) {
        val entry = tests[id]
        if (entry == null || entry.first.userId != userId || entry.second) false else { tests[id] = entry.first to true; true }
    }

    override fun purgeBefore(before: Instant) { synchronized(tests) { tests.values.removeAll { it.first.createdAt.isBefore(before) } } }
}
