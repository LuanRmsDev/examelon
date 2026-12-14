package app.examelon.feature.placement

import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.PlacementClip
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession
import app.examelon.shared.api.PlacementTiming
import app.examelon.shared.exercise.ExerciseAnswers

/** [LIMIT_REACHED]: the free plan's test is used (or today's), which is not a failure: the screen explains it and offers no retry. */
enum class PlacementStep { INTRO, STARTING, START_FAILED, LIMIT_REACHED, PLAYING, SUBMITTING, SUBMIT_FAILED, RESULT }

/** One question of the test, whatever its kind. [seconds] is how long it lasts: the timer runs from the moment it is shown. */
sealed interface PlacementQuestion {
    val key: String
    val skill: String
    val seconds: Int
}

/** A question from a set (grammar, vocabulary, reading, listening) with the block it belongs to. */
data class ExerciseQuestion(val part: Int, override val skill: String, val item: ExerciseItem) : PlacementQuestion {
    override val key: String get() = answerKey(part, item.id)
    override val seconds: Int get() = PlacementTiming.seconds(skill, item)
}

/** A speaking question: listen to the clip and say it back. The answer is a recording sent as soon as it is made. */
data class SpeakingQuestion(val clip: PlacementClip) : PlacementQuestion {
    override val key: String get() = "speaking/${clip.index}"
    override val skill: String get() = "speaking"
    override val seconds: Int get() = PlacementTiming.SPEAKING_SEC
}

/** Where a recording is: on its way to the server, kept, or not sent. */
enum class SpeakStatus { SENDING, SENT, FAILED }

/** Item ids repeat from one set to the next, so an answer is kept under the block's index and the item's id. */
fun answerKey(part: Int, itemId: String) = "$part/$itemId"

data class PlacementState(
    val step: PlacementStep = PlacementStep.INTRO,
    val session: PlacementSession? = null,
    /** The question on screen, counted across the whole test. */
    val position: Int = 0,
    val answers: Map<String, List<String>> = emptyMap(),
    val result: PlacementResult? = null,
    /** A problem to show (the test could not start, the answers could not be sent). */
    val message: String? = null,
    /** When the question on screen ends, in the same clock as the ViewModel's (epoch milliseconds). 0 before the first one. */
    val deadlineMs: Long = 0,
    /** The state of each speaking recording, by the clip's index. */
    val speak: Map<Int, SpeakStatus> = emptyMap(),
    /** Why the last recording could not be sent. */
    val speakMessage: String? = null,
) {
    /** The questions in the order they are asked: the parts first, then speaking. */
    val questions: List<PlacementQuestion> = session?.let { s ->
        s.parts.flatMapIndexed { i, p -> p.set.items.map { ExerciseQuestion(i, p.skill, it) } } + s.speaking.map { SpeakingQuestion(it) }
    }.orEmpty()
    val current: PlacementQuestion? get() = questions.getOrNull(position)
    val isLast: Boolean get() = questions.isNotEmpty() && position == questions.lastIndex
    val unanswered: Int get() = questions.count { !isAnswered(it) }

    /** Whether the question has its answer: a choice or text given, an order completed, or a recording kept by the server. */
    fun isAnswered(q: PlacementQuestion): Boolean = when (q) {
        is SpeakingQuestion -> speak[q.clip.index] == SpeakStatus.SENT
        is ExerciseQuestion -> ExerciseAnswers.answered(q.item, answers[q.key])
    }

    /** The question on screen has its answer, so the learner may go on. Only the timer moves a test on without one. */
    val canContinue: Boolean get() = current?.let(::isAnswered) == true
}

sealed interface PlacementIntent {
    /** The learner chose to begin. The server counts the test from this moment. */
    data object Start : PlacementIntent
    data object Retry : PlacementIntent
    data class Choose(val part: Int, val item: ExerciseItem, val optionId: String) : PlacementIntent
    data class SetSlot(val part: Int, val item: ExerciseItem, val slot: Int, val text: String) : PlacementIntent
    data class AddPiece(val part: Int, val item: ExerciseItem, val optionId: String) : PlacementIntent
    data class RemovePiece(val part: Int, val item: ExerciseItem, val optionId: String) : PlacementIntent
    /** Moves on, by the learner's choice, once the question is answered (ignored before). There is no going back: every question has its own time. */
    data object Next : PlacementIntent

    /** The question's time ran out: whatever was answered stays, and the test moves on (or is sent, after the last one). */
    data object TimeUp : PlacementIntent

    /** A recording of speaking question [index], to send to the server. */
    class Speak(val index: Int, val wav: ByteArray) : PlacementIntent
    data object Submit : PlacementIntent

    /** After sending failed: back to the questions with every answer in place. */
    data object KeepEditing : PlacementIntent
}
