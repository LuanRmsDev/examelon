package app.examelon.speaking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.examelon.audio.isSilentWav
import app.examelon.core.ApiException
import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingTask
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

private const val TICK_MS = 100

/**
 * Drives one Speaking session: choose a task, read the prompt, prepare (topics), record, see the feedback, go on.
 * Survives rotation. The microphone belongs to the screen, so recording is an effect it carries out and reports back
 * as intents. The recording is sent to the server and dropped; nothing is stored on the device.
 */
class SpeakingViewModel(
    private val backend: SpeakingBackend,
    /** The order prompts are shown in. Replaced in tests. */
    private val shuffle: (List<SpeakingPrompt>) -> List<SpeakingPrompt> = { it.shuffled() },
) : ViewModel() {
    private val _state = MutableStateFlow(SpeakingState())
    val state: StateFlow<SpeakingState> = _state.asStateFlow()

    private val _effects = Channel<SpeakingEffect>(Channel.BUFFERED)
    val effects: Flow<SpeakingEffect> = _effects.receiveAsFlow()

    private var prompts: List<SpeakingPrompt> = emptyList()
    private var index = 0
    private var timer: Job? = null
    private var loadJob: Job? = null
    private var scoreJob: Job? = null
    private var starting = false

    fun onIntent(intent: SpeakingIntent) {
        when (intent) {
            SpeakingIntent.Open -> open()
            SpeakingIntent.Close -> close()
            is SpeakingIntent.ChooseTask -> load(intent.task)
            SpeakingIntent.BackToTasks -> backToTasks()
            SpeakingIntent.Reload -> _state.value.task?.let(::load)
            SpeakingIntent.Begin -> begin()
            SpeakingIntent.SkipPreparation -> skipPreparation()
            SpeakingIntent.StopRecording -> stopRecording()
            is SpeakingIntent.RecorderStarted -> recorderStarted(intent.ok)
            is SpeakingIntent.RecorderStopped -> recorderStopped(intent.wav)
            SpeakingIntent.TryAgain -> tryAgain()
            SpeakingIntent.Next -> next()
        }
    }

    private fun update(change: (SpeakingState) -> SpeakingState) = _state.update(change)
    private fun send(effect: SpeakingEffect) { _effects.trySend(effect) }

    private fun open() {
        val s = _state.value
        val timerDead = timer?.isActive != true
        val interrupted = (s.step == SpeakingStep.RECORDING && timerDead) || (s.step == SpeakingStep.PREPARING && timerDead) ||
            (s.step == SpeakingStep.SCORING && scoreJob?.isActive != true)
        if (interrupted) {
            // The screen was recreated while the microphone was on: the recorder went with it.
            timer?.cancel()
            starting = false
            update { it.copy(step = SpeakingStep.READY, elapsedMs = 0, prepRemainingMs = 0, message = "The recording was interrupted. Try again.") }
        }
    }

    private fun close() {
        stopAll()
        send(SpeakingEffect.CancelRecorder)
        prompts = emptyList(); index = 0
        _state.value = SpeakingState()
    }

    private fun backToTasks() {
        if (_state.value.step == SpeakingStep.SCORING) return
        stopAll()
        send(SpeakingEffect.CancelRecorder)
        prompts = emptyList(); index = 0
        _state.value = SpeakingState()
    }

    private fun stopAll() {
        timer?.cancel(); loadJob?.cancel(); scoreJob?.cancel()
        starting = false
    }

    private fun load(task: SpeakingTask) {
        loadJob?.cancel()
        update { it.copy(task = task, step = SpeakingStep.LOADING, message = null, prompt = null, feedback = null) }
        loadJob = viewModelScope.launch {
            try {
                prompts = shuffle(backend.prompts(task))
                index = 0
                update { it.copy(total = prompts.size) }
                if (prompts.isEmpty()) update { it.copy(step = SpeakingStep.NO_PROMPTS) } else show()
            } catch (e: ApiException) {
                update { it.copy(message = e.message, step = SpeakingStep.LOAD_FAILED) }
            }
        }
    }

    private fun show() {
        update { it.copy(prompt = prompts[index], number = index + 1, total = prompts.size, step = SpeakingStep.READY, feedback = null, message = null, elapsedMs = 0, prepRemainingMs = 0) }
    }

    private fun begin() {
        val s = _state.value
        val prompt = s.prompt ?: return
        if (s.step != SpeakingStep.READY || starting) return
        update { it.copy(message = null) }
        if (prompt.task == SpeakingTask.SPEAK_TOPIC && prompt.prepSeconds > 0) {
            update { it.copy(step = SpeakingStep.PREPARING, prepRemainingMs = prompt.prepSeconds * 1000) }
            timer?.cancel()
            timer = viewModelScope.launch {
                while (_state.value.prepRemainingMs > 0) { delay(TICK_MS.toLong()); update { it.copy(prepRemainingMs = (it.prepRemainingMs - TICK_MS).coerceAtLeast(0)) } }
                startRecording()
            }
        } else {
            startRecording()
        }
    }

    private fun skipPreparation() {
        if (_state.value.step != SpeakingStep.PREPARING) return
        timer?.cancel()
        startRecording()
    }

    private fun startRecording() {
        if (starting) return
        starting = true
        send(SpeakingEffect.StartRecorder)
    }

    private fun recorderStarted(ok: Boolean) {
        if (!starting) return
        starting = false
        val prompt = _state.value.prompt ?: return
        if (!ok) {
            update { it.copy(step = SpeakingStep.READY, prepRemainingMs = 0, message = "We can't use your microphone. Allow microphone access for Examelon, then try again.") }
            return
        }
        update { it.copy(step = SpeakingStep.RECORDING, elapsedMs = 0, prepRemainingMs = 0) }
        val limit = prompt.responseSeconds * 1000
        timer?.cancel()
        timer = viewModelScope.launch {
            while (_state.value.elapsedMs < limit) { delay(TICK_MS.toLong()); update { it.copy(elapsedMs = it.elapsedMs + TICK_MS) } }
            stopRecording()
        }
    }

    private fun stopRecording() {
        if (_state.value.step != SpeakingStep.RECORDING) return
        timer?.cancel()
        update { it.copy(step = SpeakingStep.SCORING) }
        send(SpeakingEffect.StopRecorder)
    }

    private fun recorderStopped(wav: ByteArray?) {
        val prompt = _state.value.prompt ?: return
        if (_state.value.step != SpeakingStep.SCORING) return
        if (wav == null) return fail("We didn't catch any audio. Try again.", prompt)
        if (isSilentWav(wav)) return fail("We didn't pick up any sound. Check that your microphone is on and not muted, then try again.", prompt)
        scoreJob = viewModelScope.launch {
            try {
                val feedback = backend.attempt(prompt.id, wav)
                if (_state.value.prompt == prompt) update { it.copy(feedback = feedback, step = SpeakingStep.RESULT) }
            } catch (e: ApiException) {
                fail(e.message ?: "Something went wrong. Try again.", prompt)
            }
        }
    }

    private fun fail(text: String, prompt: SpeakingPrompt) {
        if (_state.value.prompt == prompt) update { it.copy(message = text, step = SpeakingStep.READY, elapsedMs = 0) }
    }

    private fun tryAgain() {
        val step = _state.value.step
        if (step == SpeakingStep.RESULT || step == SpeakingStep.READY) show()
    }

    /** The next prompt in the order; after the last one the order starts over. */
    private fun next() {
        val step = _state.value.step
        if (step == SpeakingStep.SCORING || prompts.isEmpty()) return
        if (step == SpeakingStep.RECORDING || step == SpeakingStep.PREPARING) { timer?.cancel(); starting = false; send(SpeakingEffect.CancelRecorder) }
        index = (index + 1) % prompts.size
        show()
    }

    override fun onCleared() {
        stopAll()
        send(SpeakingEffect.CancelRecorder)
    }
}
