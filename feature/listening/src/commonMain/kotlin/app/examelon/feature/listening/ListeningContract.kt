package app.examelon.feature.listening

import app.examelon.domain.listening.ListeningSession
import app.examelon.domain.listening.TestMode
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTestSummary
import app.examelon.shared.api.QuestionReview

enum class Stage { LOADING, LIST, LIST_FAILED, STARTING, START_FAILED, RUNNING, SUBMITTING, SUBMIT_FAILED, RESULT }

/** Everything the listening screens draw. */
data class ListeningState(
    val stage: Stage = Stage.LOADING,
    val tests: List<ListeningTestSummary> = emptyList(),
    /** The task type whose tests are listed; null while the learner is choosing one. */
    val taskType: String? = null,
    val mode: TestMode = TestMode.PRACTICE,
    val session: ListeningSession? = null,
    val result: ListeningResult? = null,
    /** A problem to show (could not load, check or submit). Cleared on the next action. */
    val message: String? = null,
    /** Practice mode: the review of each question the learner has checked. */
    val feedback: Map<String, QuestionReview> = emptyMap(),
    /** The question being checked right now. */
    val checking: String? = null,
) {
    /** The tests of the chosen task type. */
    val testsOfType: List<ListeningTestSummary> get() = tests.filter { it.typeCode == taskType }
}

/** The task type a test is listed under. An older server sends none: those go under "Other". */
val ListeningTestSummary.typeCode: String get() = taskType ?: OTHER_TASK_TYPE

const val OTHER_TASK_TYPE = "other"

/** What the learner or the system did. */
sealed interface ListeningIntent {
    /** The screen opened. Loads the list unless it is already there (a rotation must not reload). */
    data object Open : ListeningIntent
    /** The screen closed: forget the run so the next opening starts clean. */
    data object Close : ListeningIntent
    data object Reload : ListeningIntent
    data class ChangeMode(val mode: TestMode) : ListeningIntent
    /** Lists the tests of a task type, or (null) goes back to the task types. */
    data class ChooseType(val taskType: String?) : ListeningIntent
    data class Start(val test: ListeningTestSummary) : ListeningIntent
    /** [playing]: whether the recording is playing right now, which the player (not the ViewModel) knows. */
    data class TogglePlay(val playing: Boolean) : ListeningIntent
    data class Choose(val question: ListeningQuestion, val optionId: String) : ListeningIntent
    data class SetSlot(val question: ListeningQuestion, val slot: Int, val text: String) : ListeningIntent
    data class Check(val question: ListeningQuestion) : ListeningIntent
    data object NextPart : ListeningIntent
    data object PreviousPart : ListeningIntent
    data object Submit : ListeningIntent
    /** After sending failed in an exam: back to the questions. The clock restarts only if there is time left. */
    data object ResumeAnswering : ListeningIntent
    data object Again : ListeningIntent
    data object LeaveTest : ListeningIntent
}

/** One-off things for the screen to do. The player belongs to the screen, so playing is an effect. */
sealed interface ListeningEffect {
    data class PlayAudio(val url: String) : ListeningEffect
    data object StopAudio : ListeningEffect
}
