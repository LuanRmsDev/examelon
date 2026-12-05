package app.examelon.listenrepeat

import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.FilterOptions

enum class Step { LOADING, LOAD_FAILED, NO_MATCH, READY, RECORDING, SCORING, RESULT }

/** Longest answer we record. Clips are at most 5 s, so this leaves room to hesitate. */
const val MAX_RECORDING_MS = 12_000

/** Everything the Listen & repeat screen draws. */
data class ListenRepeatState(
    val step: Step = Step.LOADING,
    /** A problem to show under the controls (microphone denied, scoring failed). Cleared on the next action. */
    val message: String? = null,
    val result: AttemptResponse? = null,
    val elapsedMs: Int = 0,
    val number: Int = 0,
    val total: Int = 0,
    /** True once the current clip has played to its end: recording before hearing all of it makes no sense. */
    val hasListened: Boolean = false,
    /** What the learner can filter by. Null until loaded (the exercise works without it). */
    val options: FilterOptions? = null,
    /** Selected accents and lengths. Nothing selected means "any". */
    val accents: Set<String> = emptySet(),
    val lengths: Set<ClipLength> = emptySet(),
)

sealed interface ListenRepeatIntent {
    /** The screen opened. Loads unless a session is already there (a rotation must not restart it). */
    data object Open : ListenRepeatIntent
    data object Close : ListenRepeatIntent
    data object Reload : ListenRepeatIntent
    data class ToggleAccent(val name: String) : ListenRepeatIntent
    data class ToggleLength(val length: ClipLength) : ListenRepeatIntent
    data object ClearFilters : ListenRepeatIntent
    /** [playing]: whether the clip is playing now, which the player (not the ViewModel) knows. */
    data class TogglePlay(val playing: Boolean) : ListenRepeatIntent
    /** The player reached the end of a clip. */
    data class ClipFinished(val clipId: String) : ListenRepeatIntent
    data object StartRecording : ListenRepeatIntent
    data object StopRecording : ListenRepeatIntent
    /** The recorder answered [ListenRepeatEffect.StartRecorder]. */
    data class RecorderStarted(val ok: Boolean) : ListenRepeatIntent
    /** The recorder answered [ListenRepeatEffect.StopRecorder] with the WAV, or null when it had nothing. */
    class RecorderStopped(val wav: ByteArray?) : ListenRepeatIntent
    data object Next : ListenRepeatIntent
}

/** Things for the screen to do with the audio hardware, which it owns. */
sealed interface ListenRepeatEffect {
    data class PlayAudio(val url: String, val clipId: String) : ListenRepeatEffect
    data object StopAudio : ListenRepeatEffect
    data class Prefetch(val url: String) : ListenRepeatEffect
    data object StartRecorder : ListenRepeatEffect
    data object StopRecorder : ListenRepeatEffect
    data object CancelRecorder : ListenRepeatEffect
}
