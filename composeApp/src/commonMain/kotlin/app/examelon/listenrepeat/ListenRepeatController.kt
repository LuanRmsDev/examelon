package app.examelon.listenrepeat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.examelon.audio.AudioPlayer
import app.examelon.audio.AudioRecorder
import app.examelon.audio.isSilentWav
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

/** When this few clips are left in the batch, the next batch is requested. */
private const val PREFETCH_AHEAD = 3

/** Drives one practice session: listen to a clip, say it back, see the score, move on. */
class ListenRepeatController(
    private val scope: CoroutineScope,
    private val api: ListenRepeatApi,
    val player: AudioPlayer,
    private val recorder: AudioRecorder,
    /** Accents a session starts with (Settings). Empty means all. */
    defaultAccents: Set<String> = emptySet(),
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
    /** True once the current clip has played to its end: recording before hearing all of it makes no sense. */
    var hasListened by mutableStateOf(false)
        private set

    /** What the learner can filter by. Null until loaded (the exercise works without it). */
    var options by mutableStateOf<FilterOptions?>(null)
        private set
    /** Selected accents and lengths. Nothing selected means "any". */
    var accents by mutableStateOf(defaultAccents)
        private set
    var lengths by mutableStateOf<Set<ClipLength>>(emptySet())
        private set

    private var clips: List<ClipSummary> = emptyList()
    private var index = 0
    /** Which random order this session follows, and where the next batch starts (null: that was the last one). */
    private var seed: Long? = null
    private var nextOffset: Int? = null
    private var moreJob: Job? = null
    private var timer: Job? = null
    private var loadJob: Job? = null
    private var starting = false

    val current: ClipSummary? get() = clips.getOrNull(index)

    fun load() {
        loadJob?.cancel()
        moreJob?.cancel()
        moreJob = null
        step = Step.LOADING
        message = null
        player.stop()
        loadJob = scope.launch {
            try {
                if (options == null) options = runCatching { api.filterOptions() }.getOrNull()
                // A saved default that the catalog no longer has would show an empty session.
                options?.let { o -> accents = accents.filterTo(mutableSetOf()) { name -> o.accents.any { it.name == name } } }
                val first = api.clips(accents, lengths)
                clips = first.clips
                seed = first.seed
                nextOffset = first.nextOffset
                index = 0
                total = first.total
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
        if (player.isPlaying) player.stop() else playCurrent()
    }

    /** Plays the current clip. It only counts as heard when it reaches the end, so stopping early keeps recording locked. */
    private fun playCurrent() {
        val clip = current ?: return
        player.play(api.audioUrl(clip)) { if (current?.id == clip.id) hasListened = true }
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
                if (isSilentWav(wav)) {
                    // Nothing came in: a muted or unplugged microphone, or an emulator whose microphone is off.
                    fail("We didn't pick up any sound. Check that your microphone is on and not muted, then try again.", clip)
                    return@launch
                }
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
        if (index + 1 < clips.size) advance()
        else if (nextOffset != null) {
            // The learner got ahead of the download: wait for the batch instead of starting over.
            step = Step.LOADING
            loadJob = scope.launch {
                fetchMore().join()
                if (index + 1 < clips.size) advance() else load()
            }
        } else {
            load()
        }
    }

    private fun advance() {
        index++
        showClip()
        playCurrent()
    }

    /** Asks for the next batch (once at a time) and starts downloading its first clip's audio. */
    private fun fetchMore(): Job {
        moreJob?.takeIf { it.isActive }?.let { return it }
        val offset = nextOffset ?: return Job().also { it.complete() }
        val job = scope.launch {
            try {
                val page = api.clips(accents, lengths, seed = seed, offset = offset)
                clips = clips + page.clips
                nextOffset = page.nextOffset
                total = page.total
            } catch (e: ApiException) {
                // Offline or a hiccup: the next tap on "Next" tries again.
            }
        }
        moreJob = job
        return job
    }

    fun dispose() {
        timer?.cancel()
        loadJob?.cancel()
        moreJob?.cancel()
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
        // Keep a few clips ahead and have the next audio on the device before the learner gets there.
        if (nextOffset != null && clips.size - index <= PREFETCH_AHEAD) fetchMore()
        clips.getOrNull(index)?.let { player.prefetch(api.audioUrl(it)) }
        clips.getOrNull(index + 1)?.let { player.prefetch(api.audioUrl(it)) }
    }
}
