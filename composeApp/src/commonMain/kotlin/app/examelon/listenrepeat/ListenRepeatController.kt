package app.examelon.listenrepeat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.examelon.audio.AudioPlayer
import app.examelon.audio.AudioRecorder
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.ClipSummary
import app.examelon.shared.api.FilterOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Step { LOADING, LOAD_FAILED, NO_MATCH, READY, RECORDING, SCORING, RESULT }

/** Longest answer we record. Clips are at most 5 s, so this leaves room to hesitate. */
const val MAX_RECORDING_MS = 12_000

/** Drives one practice session: listen to a clip, say it back, see the score, move on. */
class ListenRepeatController(
    private val scope: CoroutineScope,
    private val api: ListenRepeatApi,
    val player: AudioPlayer,
    private val recorder: AudioRecorder,
) {
    var step by mutableStateOf(Step.LOADING)
        private set
    /** A problem to show under the controls (microphone denied, scoring failed). Cleared on the next action. */
    var message by mutableStateOf<String?>(null)
        private set
    var result by mutableStateOf<AttemptResponse?>(null)
        private set
    var elapsedMs by mutableIntStateOf(0)
        private set
    var number by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    /** True once the learner has played the current clip: recording before listening makes no sense. */
    var hasListened by mutableStateOf(false)
        private set

    /** What the learner can filter by. Null until loaded (the exercise works without it). */
    var options by mutableStateOf<FilterOptions?>(null)
        private set
    /** Selected accents and lengths. Nothing selected means "any". */
    var accents by mutableStateOf<Set<String>>(emptySet())
        private set
    var lengths by mutableStateOf<Set<ClipLength>>(emptySet())
        private set

    private var clips: List<ClipSummary> = emptyList()
    private var index = 0
    private var timer: Job? = null
    private var loadJob: Job? = null
    private var starting = false

    val current: ClipSummary? get() = clips.getOrNull(index)

    fun load() {
        loadJob?.cancel()
        step = Step.LOADING
        message = null
        player.stop()
        loadJob = scope.launch {
            try {
                if (options == null) options = runCatching { api.filterOptions() }.getOrNull()
                clips = api.clips(accents, lengths)
                index = 0
                total = clips.size
                if (clips.isEmpty()) { result = null; number = 0; step = Step.NO_MATCH } else showClip()
            } catch (e: ApiException) {
                message = e.message
                step = Step.LOAD_FAILED
            }
        }
    }

    fun toggleAccent(name: String) {
        accents = if (name in accents) accents - name else accents + name
        load()
    }

    fun toggleLength(length: ClipLength) {
        lengths = if (length in lengths) lengths - length else lengths + length
        load()
    }

    fun clearFilters() {
        accents = emptySet()
        lengths = emptySet()
        load()
    }

    fun play() {
        val clip = current ?: return
        if (step == Step.RECORDING || step == Step.SCORING) return
        if (player.isPlaying) player.stop() else {
            hasListened = true
            player.play(api.audioUrl(clip.id))
        }
    }

    fun startRecording() {
        if ((step != Step.READY && step != Step.RESULT) || starting) return
        starting = true
        player.stop()
        message = null
        scope.launch {
            val started = try { recorder.start() } finally { starting = false }
            if (!started) {
                message = "We can't use your microphone. Allow microphone access for Examelon, then try again."
                return@launch
            }
            result = null
            step = Step.RECORDING
            elapsedMs = 0
            timer = launch {
                while (elapsedMs < MAX_RECORDING_MS) { delay(100); elapsedMs += 100 }
                stopRecording()
            }
        }
    }

    fun stopRecording() {
        if (step != Step.RECORDING) return
        val clip = current ?: return
        timer?.cancel()
        step = Step.SCORING
        scope.launch {
            try {
                val wav = recorder.stop()
                if (wav == null) { fail("We didn't catch any audio. Try again.", clip); return@launch }
                result = api.attempt(clip.id, wav)
                step = Step.RESULT
            } catch (e: ApiException) {
                fail(e.message ?: "Something went wrong. Try again.", clip)
            }
        }
    }

    private fun fail(text: String, clip: ClipSummary) {
        if (current == clip) { message = text; step = Step.READY }
    }

    /** Moves to the next clip and plays it. After the last clip, starts over with a new order. */
    fun next() {
        if (step == Step.RECORDING) { timer?.cancel(); recorder.cancel() }
        if (step == Step.SCORING) return
        player.stop()
        if (index + 1 < clips.size) {
            index++
            showClip()
            current?.let { hasListened = true; player.play(api.audioUrl(it.id)) }
        } else {
            load()
        }
    }

    fun dispose() {
        timer?.cancel()
        loadJob?.cancel()
        recorder.cancel()
        player.stop()
    }

    private fun showClip() {
        result = null
        message = null
        elapsedMs = 0
        number = index + 1
        hasListened = false
        step = Step.READY
    }
}
