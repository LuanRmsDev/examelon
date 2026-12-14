package app.examelon.feature.listenrepeat

import app.examelon.core.ApiException
import app.examelon.core.audio.isSilentWav
import app.examelon.domain.listenrepeat.ListenRepeatBackend
import app.examelon.domain.listenrepeat.MAX_RECORDING_MS
import app.examelon.shared.api.ClipSummary
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** When this few clips are left in the batch, the next batch is requested. */
private const val PREFETCH_AHEAD = 3

/**
 * Drives one practice session: listen to a clip, say it back, see the score, move on. Survives rotation.
 * The player and the microphone belong to the screen, so playing and recording are effects it carries out and
 * reports back as intents.
 */
class ListenRepeatViewModel(
    private val backend: ListenRepeatBackend,
    /** Accents a session starts with (Settings). Empty means all. */
    defaultAccents: Set<String> = emptySet(),
) : ViewModel() {
    private val _state = MutableStateFlow(ListenRepeatState(accents = defaultAccents))
    val state: StateFlow<ListenRepeatState> = _state.asStateFlow()

    private val _effects = Channel<ListenRepeatEffect>(Channel.BUFFERED)
    val effects: Flow<ListenRepeatEffect> = _effects.receiveAsFlow()

    private var clips: List<ClipSummary> = emptyList()
    private var index = 0
    /** Which random order this session follows, and where the next batch starts (null: that was the last one). */
    private var seed: Long? = null
    private var nextOffset: Int? = null
    private var moreJob: Job? = null
    private var timer: Job? = null
    private var loadJob: Job? = null
    private var scoreJob: Job? = null
    private var starting = false

    private val current: ClipSummary? get() = clips.getOrNull(index)

    fun onIntent(intent: ListenRepeatIntent) {
        when (intent) {
            ListenRepeatIntent.Open -> open()
            ListenRepeatIntent.Close -> close()
            ListenRepeatIntent.Reload -> load()
            is ListenRepeatIntent.ToggleAccent -> { update { it.copy(accents = it.accents.toggled(intent.name)) }; load() }
            is ListenRepeatIntent.ToggleLength -> { update { it.copy(lengths = it.lengths.toggled(intent.length)) }; load() }
            ListenRepeatIntent.ClearFilters -> { update { it.copy(accents = emptySet(), lengths = emptySet()) }; load() }
            is ListenRepeatIntent.TogglePlay -> togglePlay(intent.playing)
            is ListenRepeatIntent.ClipFinished -> if (current?.id == intent.clipId) update { it.copy(hasListened = true) }
            ListenRepeatIntent.StartRecording -> startRecording()
            ListenRepeatIntent.StopRecording -> stopRecording()
            is ListenRepeatIntent.RecorderStarted -> recorderStarted(intent.ok)
            is ListenRepeatIntent.RecorderStopped -> recorderStopped(intent.wav)
            ListenRepeatIntent.Next -> next()
        }
    }

    private fun update(change: (ListenRepeatState) -> ListenRepeatState) = _state.update(change)
    private fun send(effect: ListenRepeatEffect) { _effects.trySend(effect) }
    private fun <T> Set<T>.toggled(item: T) = if (item in this) this - item else this + item

    private var closed = false

    private fun open() {
        if (closed) {
            closed = false
            // Keep what the learner chose and what was loaded about the filters; the session itself starts over.
            _state.value = ListenRepeatState(options = _state.value.options, accents = _state.value.accents, lengths = _state.value.lengths)
        }
        val s = _state.value
        val interrupted = s.step == Step.RECORDING || (s.step == Step.SCORING && scoreJob?.isActive != true)
        when {
            // The screen was recreated while the microphone was on: the recorder went with it.
            interrupted -> {
                timer?.cancel()
                starting = false
                update { it.copy(step = Step.READY, elapsedMs = 0, message = "The recording was interrupted. Try again.") }
            }
            s.step == Step.LOADING && loadJob?.isActive != true -> load()
        }
    }

    private fun close() {
        timer?.cancel(); loadJob?.cancel(); moreJob?.cancel(); scoreJob?.cancel()
        starting = false
        send(ListenRepeatEffect.CancelRecorder)
        send(ListenRepeatEffect.StopAudio)
        clips = emptyList(); index = 0; seed = null; nextOffset = null
        // The state is reset when the screen next opens, not now: the screen is still on view while it slides out and must not flash a spinner.
        closed = true
    }

    private fun load() {
        loadJob?.cancel()
        moreJob?.cancel()
        moreJob = null
        update { it.copy(step = Step.LOADING, message = null) }
        send(ListenRepeatEffect.StopAudio)
        loadJob = viewModelScope.launch {
            try {
                if (_state.value.options == null) runCatching { backend.filterOptions() }.getOrNull()?.let { o -> update { it.copy(options = o) } }
                // A saved default that the catalog no longer has would show an empty session.
                _state.value.options?.let { o -> update { s -> s.copy(accents = s.accents.filterTo(mutableSetOf()) { name -> o.accents.any { it.name == name } }) } }
                val s = _state.value
                val first = backend.clips(s.accents, s.lengths)
                clips = first.clips
                seed = first.seed
                nextOffset = first.nextOffset
                index = 0
                update { it.copy(total = first.total) }
                if (clips.isEmpty()) update { it.copy(result = null, number = 0, step = Step.NO_MATCH) } else showClip()
            } catch (e: ApiException) {
                update { it.copy(message = e.message, step = Step.LOAD_FAILED) }
            }
        }
    }

    private fun togglePlay(playing: Boolean) {
        current ?: return
        val step = _state.value.step
        if (step == Step.RECORDING || step == Step.SCORING) return
        if (playing) send(ListenRepeatEffect.StopAudio) else playCurrent()
    }

    /** Plays the current clip. It only counts as heard when it reaches the end, so stopping early keeps recording locked. */
    private fun playCurrent() {
        val clip = current ?: return
        send(ListenRepeatEffect.PlayAudio(backend.audioUrl(clip), clip.id))
    }

    private fun startRecording() {
        val step = _state.value.step
        if ((step != Step.READY && step != Step.RESULT) || starting) return
        starting = true
        send(ListenRepeatEffect.StopAudio)
        update { it.copy(message = null) }
        send(ListenRepeatEffect.StartRecorder)
    }

    private fun recorderStarted(ok: Boolean) {
        if (!starting) return
        starting = false
        if (!ok) {
            update { it.copy(message = "We can't use your microphone. Allow microphone access for Examelon, then try again.") }
            return
        }
        update { it.copy(result = null, step = Step.RECORDING, elapsedMs = 0) }
        timer?.cancel()
        timer = viewModelScope.launch {
            while (_state.value.elapsedMs < MAX_RECORDING_MS) { delay(100); update { it.copy(elapsedMs = it.elapsedMs + 100) } }
            stopRecording()
        }
    }

    private fun stopRecording() {
        if (_state.value.step != Step.RECORDING) return
        timer?.cancel()
        update { it.copy(step = Step.SCORING) }
        send(ListenRepeatEffect.StopRecorder)
    }

    private fun recorderStopped(wav: ByteArray?) {
        val clip = current ?: return
        if (_state.value.step != Step.SCORING) return
        if (wav == null) return fail("We didn't catch any audio. Try again.", clip)
        if (isSilentWav(wav)) {
            // Nothing came in: a muted or unplugged microphone, or an emulator whose microphone is off.
            return fail("We didn't pick up any sound. Check that your microphone is on and not muted, then try again.", clip)
        }
        scoreJob = viewModelScope.launch {
            try {
                val result = backend.attempt(clip.id, wav)
                update { it.copy(result = result, step = Step.RESULT) }
            } catch (e: ApiException) {
                fail(e.message ?: "Something went wrong. Try again.", clip)
            }
        }
    }

    private fun fail(text: String, clip: ClipSummary) {
        if (current == clip) update { it.copy(message = text, step = Step.READY) }
    }

    /** Moves to the next clip and plays it. After the last clip, starts over with a new order. */
    private fun next() {
        val step = _state.value.step
        if (step == Step.RECORDING) { timer?.cancel(); send(ListenRepeatEffect.CancelRecorder) }
        if (step == Step.SCORING) return
        send(ListenRepeatEffect.StopAudio)
        if (index + 1 < clips.size) advance()
        else if (nextOffset != null) {
            // The learner got ahead of the download: wait for the batch instead of starting over.
            update { it.copy(step = Step.LOADING) }
            loadJob = viewModelScope.launch {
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
        val job = viewModelScope.launch {
            try {
                val s = _state.value
                val page = backend.clips(s.accents, s.lengths, seed = seed, offset = offset)
                clips = clips + page.clips
                nextOffset = page.nextOffset
                update { it.copy(total = page.total) }
            } catch (e: ApiException) {
                // Offline or a hiccup: the next tap on "Next" tries again.
            }
        }
        moreJob = job
        return job
    }

    private fun showClip() {
        update { it.copy(result = null, message = null, elapsedMs = 0, number = index + 1, hasListened = false, step = Step.READY) }
        // Keep a few clips ahead and have the next audio on the device before the learner gets there.
        if (nextOffset != null && clips.size - index <= PREFETCH_AHEAD) fetchMore()
        clips.getOrNull(index)?.let { send(ListenRepeatEffect.Prefetch(backend.audioUrl(it))) }
        clips.getOrNull(index + 1)?.let { send(ListenRepeatEffect.Prefetch(backend.audioUrl(it))) }
    }

    override fun onCleared() {
        timer?.cancel(); loadJob?.cancel(); moreJob?.cancel(); scoreJob?.cancel()
        send(ListenRepeatEffect.CancelRecorder)
    }
}
