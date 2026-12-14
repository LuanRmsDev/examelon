package app.examelon.feature.speaking

import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingTask

enum class SpeakingStep { CHOOSE, LOADING, LOAD_FAILED, NO_PROMPTS, READY, PREPARING, RECORDING, SCORING, RESULT }

/** Everything the Speaking screen draws. */
data class SpeakingState(
    val step: SpeakingStep = SpeakingStep.CHOOSE,
    val task: SpeakingTask? = null,
    val prompt: SpeakingPrompt? = null,
    val number: Int = 0,
    val total: Int = 0,
    /** Counts down during [SpeakingStep.PREPARING]. */
    val prepRemainingMs: Int = 0,
    /** Counts up during [SpeakingStep.RECORDING]; the limit is the prompt's `responseSeconds`. */
    val elapsedMs: Int = 0,
    /** A problem to show under the controls (microphone denied, analysis failed). Cleared on the next action. */
    val message: String? = null,
    val feedback: SpeakingFeedback? = null,
)

sealed interface SpeakingIntent {
    /** The screen opened. Does nothing to a session already under way (a rotation must not restart it). */
    data object Open : SpeakingIntent
    data object Close : SpeakingIntent
    data class ChooseTask(val task: SpeakingTask) : SpeakingIntent
    data object BackToTasks : SpeakingIntent
    data object Reload : SpeakingIntent
    /** Read aloud: start recording. Topic: start the preparation time (or recording, when there is none). */
    data object Begin : SpeakingIntent
    data object SkipPreparation : SpeakingIntent
    data object StopRecording : SpeakingIntent
    /** The recorder answered [SpeakingEffect.StartRecorder]. */
    data class RecorderStarted(val ok: Boolean) : SpeakingIntent
    /** The recorder answered [SpeakingEffect.StopRecorder] with the WAV, or null when it had nothing. */
    class RecorderStopped(val wav: ByteArray?) : SpeakingIntent
    /** Same prompt again. */
    data object TryAgain : SpeakingIntent
    data object Next : SpeakingIntent
}

/** Things for the screen to do with the microphone, which it owns. */
sealed interface SpeakingEffect {
    data object StartRecorder : SpeakingEffect
    data object StopRecorder : SpeakingEffect
    data object CancelRecorder : SpeakingEffect
}
