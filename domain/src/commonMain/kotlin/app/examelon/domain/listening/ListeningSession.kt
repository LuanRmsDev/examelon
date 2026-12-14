package app.examelon.domain.listening

import app.examelon.shared.api.AnswerSubmission
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.SubmitRequest

enum class TestMode(val wire: String) { PRACTICE("practice"), EXAM("exam") }

/**
 * One run through a test: where the learner is, what they answered, how many times they played each recording and,
 * in exam mode, how much time is left. Immutable: every change returns a new session, so it can sit inside a
 * [ListeningState] and be tested without a UI, a network or audio.
 */
data class ListeningSession(
    val test: ListeningTest,
    val mode: TestMode,
    val partIndex: Int = 0,
    private val answers: Map<String, List<String>> = emptyMap(),
    private val plays: Map<String, Int> = emptyMap(),
    /** Seconds left in exam mode; null when the test has no time limit or this is practice. */
    val remainingSec: Int? = test.summary.timeLimitSec.takeIf { mode == TestMode.EXAM },
    private val elapsedSec: Int = 0,
) {
    val part: ListeningPart get() = test.parts[partIndex]
    val isLastPart: Boolean get() = partIndex == test.parts.lastIndex
    val expired: Boolean get() = remainingSec?.let { it <= 0 } == true
    val totalQuestions: Int get() = test.parts.sumOf { it.questions.size }
    val answeredCount: Int get() = test.parts.flatMap { it.questions }.count { isAnswered(it) }

    fun answer(q: ListeningQuestion): List<String> = answers[q.id].orEmpty()
    fun isAnswered(q: ListeningQuestion) = answer(q).any { it.isNotBlank() }

    /** Picks an option. A single-answer question swaps the pick; a multiple-answer one toggles it, up to its limit. */
    fun choose(q: ListeningQuestion, optionId: String): ListeningSession {
        val now = answer(q)
        val next = when {
            q.selectCount <= 1 -> listOf(optionId)
            optionId in now -> now - optionId
            now.size < q.selectCount -> now + optionId
            else -> now
        }
        return copy(answers = answers + (q.id to next))
    }

    /** Types into one slot: a gap, a dictation line, or the choice for one item to match. */
    fun setSlot(q: ListeningQuestion, slot: Int, text: String): ListeningSession {
        val slots = maxOf(q.slotLabels.size, 1)
        val now = answer(q).let { it + List((slots - it.size).coerceAtLeast(0)) { "" } }
        return copy(answers = answers + (q.id to now.toMutableList().also { it[slot] = text }))
    }

    fun playsOf(p: ListeningPart) = plays[p.passageId] ?: 0

    /** Practice has no limit. In exam mode the exam's rule applies, per recording. */
    fun canPlay(p: ListeningPart): Boolean = mode == TestMode.PRACTICE || p.replayLimit == null || playsOf(p) < p.replayLimit!!

    /** Counts a play. Null (nothing counted) when the limit is used up. */
    fun registerPlay(p: ListeningPart): ListeningSession? =
        if (!canPlay(p)) null else copy(plays = plays + (p.passageId to playsOf(p) + 1))

    fun playsLeft(p: ListeningPart): Int? = if (mode == TestMode.PRACTICE || p.replayLimit == null) null else (p.replayLimit!! - playsOf(p)).coerceAtLeast(0)

    fun next(): ListeningSession = if (isLastPart) this else copy(partIndex = partIndex + 1)

    /** Practice lets the learner go back; an exam does not. */
    fun back(): ListeningSession = if (mode == TestMode.PRACTICE && partIndex > 0) copy(partIndex = partIndex - 1) else this

    /** One second passed. */
    fun tick(): ListeningSession = copy(elapsedSec = elapsedSec + 1, remainingSec = remainingSec?.let { (it - 1).coerceAtLeast(0) })

    fun submission() = SubmitRequest(
        mode = mode.wire,
        answers = test.parts.flatMap { it.questions }.map { AnswerSubmission(it.id, answer(it)) },
        // Playing once is not a replay.
        replaysUsed = test.parts.sumOf { (playsOf(it) - 1).coerceAtLeast(0) },
        durationSec = elapsedSec,
    )
}

/** What the learner can do with a typed question: it has typed slots, or slots filled from a list of options. */
val ListeningQuestion.usesTyping get() = engine == ListeningEngine.FILL_BLANKS || engine == ListeningEngine.DICTATION
val ListeningQuestion.slotCount get() = maxOf(slotLabels.size, 1)

/** "07:05" */
fun formatClock(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    return "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
}
