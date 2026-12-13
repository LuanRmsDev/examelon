package app.examelon.placement

import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.PlacementResult
import app.examelon.shared.api.PlacementSession

enum class PlacementStep { INTRO, STARTING, START_FAILED, PLAYING, SUBMITTING, SUBMIT_FAILED, RESULT }

/** One question of the test with the block it belongs to. */
data class PlacementQuestion(val part: Int, val item: ExerciseItem) {
    val key: String get() = answerKey(part, item.id)
}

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
) {
    val questions: List<PlacementQuestion> = session?.parts?.flatMapIndexed { i, p -> p.set.items.map { PlacementQuestion(i, it) } }.orEmpty()
    val current: PlacementQuestion? get() = questions.getOrNull(position)
    val isLast: Boolean get() = questions.isNotEmpty() && position == questions.lastIndex
    val unanswered: Int get() = questions.count { q -> answers[q.key].orEmpty().none { it.isNotBlank() } }
}

sealed interface PlacementIntent {
    /** The learner chose to begin. The server counts the test from this moment. */
    data object Start : PlacementIntent
    data object Retry : PlacementIntent
    data class Choose(val part: Int, val item: ExerciseItem, val optionId: String) : PlacementIntent
    data class SetSlot(val part: Int, val item: ExerciseItem, val slot: Int, val text: String) : PlacementIntent
    data class AddPiece(val part: Int, val item: ExerciseItem, val optionId: String) : PlacementIntent
    data class RemovePiece(val part: Int, val item: ExerciseItem, val optionId: String) : PlacementIntent
    data object Previous : PlacementIntent
    data object Next : PlacementIntent
    data object Submit : PlacementIntent

    /** After sending failed: back to the questions with every answer in place. */
    data object KeepEditing : PlacementIntent
}
