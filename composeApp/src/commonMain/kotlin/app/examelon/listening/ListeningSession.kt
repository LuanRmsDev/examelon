package app.examelon.listening

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import app.examelon.shared.api.AnswerSubmission
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningTest
import app.examelon.shared.api.SubmitRequest

enum class TestMode(val wire: String) { PRACTICE("practice"), EXAM("exam") }

/**
 * One run through a test: where the learner is, what they answered, how many times they played each recording and,
 * in exam mode, how much time is left. No network and no audio, so the rules are easy to test; the controller does the I/O.
 */
class ListeningSession(val test: ListeningTest, val mode: TestMode) {
    var partIndex by mutableIntStateOf(0)
        private set
    private val answers = mutableStateMapOf<String, List<String>>()
    private val plays = mutableStateMapOf<String, Int>()

    /** Seconds left in exam mode; null when the test has no time limit or this is practice. */
    var remainingSec by mutableStateOf(test.summary.timeLimitSec.takeIf { mode == TestMode.EXAM })
        private set
    private var elapsedSec = 0

    val part: ListeningPart get() = test.parts[partIndex]
    val isLastPart: Boolean get() = partIndex == test.parts.lastIndex
    val expired: Boolean get() = remainingSec?.let { it <= 0 } == true
    val totalQuestions: Int get() = test.parts.sumOf { it.questions.size }
    val answeredCount: Int get() = test.parts.flatMap { it.questions }.count { isAnswered(it) }

    fun answer(q: ListeningQuestion): List<String> = answers[q.id].orEmpty()
    fun isAnswered(q: ListeningQuestion) = answer(q).any { it.isNotBlank() }

    /** Picks an option. A single-answer question swaps the pick; a multiple-answer one toggles it, up to its limit. */
    fun choose(q: ListeningQuestion, optionId: String) {
        val now = answer(q)
        answers[q.id] = when {
            q.selectCount <= 1 -> listOf(optionId)
            optionId in now -> now - optionId
            now.size < q.selectCount -> now + optionId
            else -> now
        }
    }

    /** Types into one slot: a gap, a dictation line, or the choice for one item to match. */
    fun setSlot(q: ListeningQuestion, slot: Int, text: String) {
        val slots = maxOf(q.slotLabels.size, 1)
        val now = answer(q).let { it + List((slots - it.size).coerceAtLeast(0)) { "" } }
        answers[q.id] = now.toMutableList().also { it[slot] = text }
    }

    fun playsOf(p: ListeningPart) = plays[p.passageId] ?: 0

    /** Practice has no limit. In exam mode the exam's rule applies, per recording. */
    fun canPlay(p: ListeningPart): Boolean = mode == TestMode.PRACTICE || p.replayLimit == null || playsOf(p) < p.replayLimit!!

    /** Counts a play. Returns false (and counts nothing) when the limit is used up. */
    fun registerPlay(p: ListeningPart): Boolean {
        if (!canPlay(p)) return false
        plays[p.passageId] = playsOf(p) + 1
        return true
    }

    fun playsLeft(p: ListeningPart): Int? = if (mode == TestMode.PRACTICE || p.replayLimit == null) null else (p.replayLimit!! - playsOf(p)).coerceAtLeast(0)

    fun next() { if (!isLastPart) partIndex++ }

    /** Practice lets the learner go back; an exam does not. */
    fun back() { if (mode == TestMode.PRACTICE && partIndex > 0) partIndex-- }

    /** One second passed. */
    fun tick() {
        elapsedSec++
        remainingSec = remainingSec?.let { (it - 1).coerceAtLeast(0) }
    }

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
