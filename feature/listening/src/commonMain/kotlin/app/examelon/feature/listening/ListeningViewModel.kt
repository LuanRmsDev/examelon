package app.examelon.feature.listening

import app.examelon.core.ApiException
import app.examelon.domain.listening.ListeningBackend
import app.examelon.domain.listening.ListeningSession
import app.examelon.domain.listening.TestMode
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningTestSummary
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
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

/**
 * Drives the listening screens: pick a test, listen and answer, then review. The rules live in [ListeningSession].
 * Survives rotation, so an exam in progress (answers, plays, the clock) is not lost when the screen is recreated.
 */
class ListeningViewModel(
    private val backend: ListeningBackend,
    /** Exam codes whose tests to list; empty lists every test. */
    private val exams: List<String> = emptyList(),
) : ViewModel() {
    private val _state = MutableStateFlow(ListeningState())
    val state: StateFlow<ListeningState> = _state.asStateFlow()

    private val _effects = Channel<ListeningEffect>(Channel.BUFFERED)
    val effects: Flow<ListeningEffect> = _effects.receiveAsFlow()

    private var timer: Job? = null
    private var loading: Job? = null
    private var starting: Job? = null
    private var lastStarted: ListeningTestSummary? = null
    private var closed = false

    fun onIntent(intent: ListeningIntent) {
        when (intent) {
            ListeningIntent.Open -> {
                if (closed) { closed = false; _state.value = ListeningState() }
                if (_state.value.stage == Stage.LOADING && loading?.isActive != true) load()
            }
            ListeningIntent.Close -> close()
            ListeningIntent.Reload -> load()
            is ListeningIntent.ChangeMode -> _state.update { it.copy(mode = intent.mode) }
            is ListeningIntent.ChooseType -> _state.update { if (it.stage == Stage.LIST) it.copy(taskType = intent.taskType, message = null) else it }
            is ListeningIntent.Start -> start(intent.test)
            is ListeningIntent.TogglePlay -> togglePlay(intent.playing)
            is ListeningIntent.Choose -> withSession { it.choose(intent.question, intent.optionId) }
            is ListeningIntent.SetSlot -> withSession { it.setSlot(intent.question, intent.slot, intent.text) }
            is ListeningIntent.Check -> check(intent.question)
            ListeningIntent.NextPart -> { stopAudio(); withSession { it.next() } }
            ListeningIntent.PreviousPart -> { stopAudio(); withSession { it.back() } }
            ListeningIntent.Submit -> submit()
            ListeningIntent.ResumeAnswering -> resumeAnswering()
            ListeningIntent.Again -> lastStarted?.let(::start)
            ListeningIntent.LeaveTest -> leaveTest()
        }
    }

    private fun withSession(change: (ListeningSession) -> ListeningSession) =
        _state.update { s -> s.session?.let { s.copy(session = change(it)) } ?: s }

    private fun stopAudio() { _effects.trySend(ListeningEffect.StopAudio) }

    private fun load() {
        timer?.cancel()
        _state.update { it.copy(stage = Stage.LOADING, message = null) }
        loading?.cancel()
        loading = viewModelScope.launch {
            try {
                val tests = backend.tests(exams).tests
                _state.update { it.copy(tests = tests, stage = Stage.LIST) }
            } catch (e: ApiException) {
                _state.update { it.copy(message = e.message, stage = Stage.LIST_FAILED) }
            }
        }
    }

    private fun start(summary: ListeningTestSummary) {
        lastStarted = summary
        _state.update { it.copy(stage = Stage.STARTING, message = null) }
        starting?.cancel()
        starting = viewModelScope.launch {
            try {
                val test = backend.test(summary.id)
                val mode = _state.value.mode
                _state.update { it.copy(session = ListeningSession(test, mode), result = null, feedback = emptyMap(), stage = Stage.RUNNING) }
                if (mode == TestMode.EXAM) startTimer()
            } catch (e: ApiException) {
                _state.update { it.copy(message = e.message, stage = Stage.START_FAILED) }
            }
        }
    }

    private fun startTimer() {
        timer?.cancel()
        timer = viewModelScope.launch {
            while (true) {
                delay(1000)
                val session = _state.value.session ?: return@launch
                val ticked = session.tick()
                withSession { ticked }
                if (ticked.expired) {
                    // Time is up: whatever is answered is what counts.
                    stopAudio()
                    submit()
                    return@launch
                }
            }
        }
    }

    /** Plays the current recording, or stops it. Each start counts as a play where the exam limits them. */
    private fun togglePlay(playing: Boolean) {
        val session = _state.value.session ?: return
        if (playing) { stopAudio(); return }
        val counted = session.registerPlay(session.part) ?: return
        withSession { counted }
        _effects.trySend(ListeningEffect.PlayAudio(session.part.audioUrl))
    }

    /** Practice mode: score one question now and show the key, the explanation and where the answer is. */
    private fun check(q: ListeningQuestion) {
        val state = _state.value
        val session = state.session ?: return
        if (state.checking != null || !session.isAnswered(q)) return
        _state.update { it.copy(checking = q.id, message = null) }
        viewModelScope.launch {
            try {
                val review = backend.check(q.id, session.answer(q))
                _state.update { it.copy(feedback = it.feedback + (q.id to review)) }
            } catch (e: ApiException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(checking = null) }
            }
        }
    }

    private fun submit() {
        val state = _state.value
        val session = state.session ?: return
        if (state.stage == Stage.SUBMITTING) return
        if (state.stage == Stage.SUBMIT_FAILED && state.session?.expired == true) { /* time was already up: send what was answered */ }
        timer?.cancel()
        stopAudio()
        _state.update { it.copy(stage = Stage.SUBMITTING, message = null) }
        viewModelScope.launch {
            try {
                val result = backend.submit(session.test.summary.id, session.submission())
                _state.update { it.copy(result = result, stage = Stage.RESULT) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // Keep the answers and freeze the clock: nothing is lost, and time spent offline is not taken from the learner.
                _state.update { it.copy(message = e.message, stage = Stage.SUBMIT_FAILED) }
            }
        }
    }

    private fun resumeAnswering() {
        val s = _state.value
        val session = s.session ?: return
        if (s.stage != Stage.SUBMIT_FAILED || session.expired) return
        _state.update { it.copy(stage = Stage.RUNNING, message = null) }
        if (session.mode == TestMode.EXAM) startTimer()
    }

    /** Back to the list of tests. */
    private fun leaveTest() {
        timer?.cancel()
        starting?.cancel()
        stopAudio()
        _state.update { it.copy(session = null, result = null, feedback = emptyMap(), stage = Stage.LIST) }
    }

    private fun close() {
        timer?.cancel()
        loading?.cancel()
        starting?.cancel()
        stopAudio()
        // Reset when the screen next opens, so the screen sliding out keeps what it shows.
        closed = true
    }

    override fun onCleared() {
        timer?.cancel()
    }
}
