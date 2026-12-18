package app.examelon.feature.exercises

import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill

enum class ExerciseStep { CHOOSE, LOADING, LOAD_FAILED, PLAYING, SUBMITTING, SUBMIT_FAILED, RESULT }

/** Everything an exercise screen (Grammar, Vocabulary, Reading) draws. */
data class ExerciseState(
    val skill: ExerciseSkill,
    val step: ExerciseStep = ExerciseStep.CHOOSE,
    val facets: ExerciseFacets? = null,
    /** The task type chosen (a set topic); null while the learner is choosing one. */
    val topic: String? = null,
    /** The level filter: null means all. */
    val level: String? = null,
    val sets: List<ExerciseSetSummary> = emptyList(),
    /** How many sets match the filters in all. */
    val total: Int = 0,
    val loadingList: Boolean = false,
    /** False until the first page has answered (or failed), so a screen that has just opened shows a spinner, not "no sets". */
    val listLoaded: Boolean = false,
    val canLoadMore: Boolean = false,
    val set: ExerciseSet? = null,
    /** The item on screen. */
    val index: Int = 0,
    /** What the learner has answered so far, by item id. */
    val answers: Map<String, List<String>> = emptyMap(),
    val result: ExerciseResult? = null,
    /** A problem to show (the list or the set could not load, the answers could not be sent). */
    val message: String? = null,
) {
    val item: ExerciseItem? get() = set?.items?.getOrNull(index)
    val isLast: Boolean get() = set != null && index == set.items.lastIndex
}

sealed interface ExerciseIntent {
    /** The screen opened. Does nothing to a session already under way (a rotation must not restart it). */
    data object Open : ExerciseIntent
    /** Opens a task type's sets, or (null) goes back to the task types. */
    data class SetTopic(val topic: String?) : ExerciseIntent
    data class SetLevel(val level: String?) : ExerciseIntent
    data object LoadMore : ExerciseIntent
    data class StartSet(val id: String) : ExerciseIntent
    data object Reload : ExerciseIntent
    /** After sending failed: go back to the questions with every answer still in place. */
    data object KeepEditing : ExerciseIntent

    /** Pick (or unpick) an option of a choice item. */
    data class Choose(val item: ExerciseItem, val optionId: String) : ExerciseIntent
    data class SetSlot(val item: ExerciseItem, val slot: Int, val text: String) : ExerciseIntent

    /** Add a piece to the end of the learner's order. */
    data class AddPiece(val item: ExerciseItem, val optionId: String) : ExerciseIntent
    data class RemovePiece(val item: ExerciseItem, val optionId: String) : ExerciseIntent
    data object Previous : ExerciseIntent
    data object Next : ExerciseIntent
    data object Submit : ExerciseIntent
    data object BackToList : ExerciseIntent
}
