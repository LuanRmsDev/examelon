package app.examelon.feature.mocktest

import app.examelon.core.ApiException
import app.examelon.domain.mock.MockBackend
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.exercise.ExerciseAnswers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Drives one mock test: what the exam is, starting it (the server counts it), then section by section (introduction, the section's
 * clock, the questions, sending the answers), and the result. The sections' clocks are the server's: the app counts down from the
 * seconds the server says are left, and a section ends by itself when they run out. Scoring is the server's; no key is ever here.
 */
class MockViewModel(
    private val exam: String,
    private val backend: MockBackend,
    private val now: () -> Long = { 0L },
) : ViewModel() {
    private val _state = MutableStateFlow(MockState())
    val state: StateFlow<MockState> = _state.asStateFlow()

    private var job: Job? = null
    private val uploads = mutableListOf<Job>()

    init { load() }

    fun onIntent(intent: MockIntent) {
        when (intent) {
            MockIntent.Load -> load()
            MockIntent.Retry -> when (_state.value.step) {
                MockStep.LOAD_FAILED -> load()
                MockStep.START_FAILED -> start()
                MockStep.OPEN_FAILED -> beginSection()
                MockStep.SUBMIT_FAILED -> submit()
                MockStep.FINISH_FAILED -> finish()
                else -> Unit
            }
            MockIntent.Start -> start()
            MockIntent.BeginSection -> beginSection()
            is MockIntent.Choose -> {
                val q = _state.value.questions.firstOrNull { it is ItemQuestion && it.part == intent.part && it.item.id == intent.item.id }
                if (q != null && _state.value.marksAsItGoes(q)) check(intent.part, intent.item, intent.optionId)
                else answer(intent.part, intent.item.id) { ExerciseAnswers.choose(intent.item, it, intent.optionId) }
            }
            is MockIntent.SetSlot -> answer(intent.part, intent.item.id) { ExerciseAnswers.setSlot(intent.item, it, intent.slot, intent.text) }
            is MockIntent.AddPiece -> answer(intent.part, intent.item.id) { ExerciseAnswers.addPiece(it, intent.optionId) }
            is MockIntent.RemovePiece -> answer(intent.part, intent.item.id) { ExerciseAnswers.removePiece(it, intent.optionId) }
            MockIntent.Next -> _state.update { if (it.step == MockStep.PLAYING && !it.isLastQuestion) at(it, it.position + 1) else it }
            is MockIntent.Played -> _state.update { s ->
                val q = s.current
                if (q != null && playKey(q) == intent.key && s.playsLeft(q) > 0) s.copy(plays = s.plays + (intent.key to (s.plays[intent.key] ?: 0) + 1)) else s
            }
            is MockIntent.QuestionTimeUp -> questionTimeUp(intent.position)
            is MockIntent.Speak -> speak(intent.index, intent.wav)
            MockIntent.FinishStage -> if (!_state.value.sending) submit()
            MockIntent.TimeUp -> submit()
            MockIntent.SkipSection -> if (_state.value.step == MockStep.SUBMIT_FAILED || _state.value.step == MockStep.OPEN_FAILED) moveOn()
        }
    }

    private fun load() {
        _state.update { MockState(step = MockStep.LOADING) }
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val found = backend.exams().exams.firstOrNull { it.code == exam }
                _state.update {
                    if (found == null) it.copy(step = MockStep.LOAD_FAILED, message = "This mock test does not exist.")
                    else it.copy(step = MockStep.INTRO, exam = found)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = MockStep.LOAD_FAILED, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(step = MockStep.LOAD_FAILED, message = UNEXPECTED) }
            }
        }
    }

    private fun start() {
        val s = _state.value
        if ((s.step != MockStep.INTRO && s.step != MockStep.START_FAILED) || s.exam?.available != true) return
        _state.update { it.copy(step = MockStep.STARTING, message = null) }
        job = viewModelScope.launch {
            try {
                val session = backend.start(exam)
                _state.update { it.copy(step = MockStep.SECTION_INTRO, session = session, section = 0) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = if (e.planLimit) MockStep.LIMIT_REACHED else MockStep.START_FAILED, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(step = MockStep.START_FAILED, message = UNEXPECTED) }
            }
        }
    }

    private fun beginSection() {
        val s = _state.value
        val session = s.session ?: return
        if (s.step != MockStep.SECTION_INTRO && s.step != MockStep.OPEN_FAILED) return
        _state.update { it.copy(step = MockStep.OPENING, message = null) }
        job = viewModelScope.launch {
            try {
                val stage = backend.startSection(session.id, s.section)
                if (stage.parts.isEmpty() && stage.speaking.isEmpty()) {
                    _state.update { it.copy(step = MockStep.OPEN_FAILED, message = EMPTY) }
                } else {
                    _state.update { show(it.copy(answers = emptyMap(), speak = emptyMap(), plays = emptyMap(), checked = emptyMap(), checking = emptySet()), stage) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = MockStep.OPEN_FAILED, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(step = MockStep.OPEN_FAILED, message = UNEXPECTED) }
            }
        }
    }

    private fun show(s: MockState, stage: MockSectionStart) =
        at(s.copy(step = MockStep.PLAYING, stage = stage, deadlineMs = now() + stage.secondsLeft * 1000L, message = null, speakMessage = null, checkMessage = null), 0, fresh = true)

    /** Puts question [position] on screen and starts its own clock, and its block's when the block is a new one. */
    private fun at(s: MockState, position: Int, fresh: Boolean = false): MockState {
        val q = s.questions.getOrNull(position)
        val part = q?.let { s.partOf(it) }
        val before = if (fresh) null else s.questions.getOrNull(s.position) as? ItemQuestion
        val newBlock = before == null || (q as? ItemQuestion)?.part != before.part
        val itemEnds = part?.itemSeconds?.takeIf { it > 0 }?.let { now() + it * 1000L } ?: 0
        val partEnds = when {
            part == null -> 0
            newBlock -> part.partSeconds.takeIf { it > 0 }?.let { now() + it * 1000L } ?: 0
            else -> s.partDeadlineMs
        }
        return s.copy(position = position, itemDeadlineMs = itemEnds, partDeadlineMs = partEnds, checkMessage = null)
    }

    /** The question's time is over: the next question, the next block when the block's own time is over, or the end of the stage. */
    private fun questionTimeUp(position: Int) {
        val s = _state.value
        if (s.step != MockStep.PLAYING || position != s.position || s.sending) return
        val q = s.current as? ItemQuestion ?: return
        val blockOver = s.partDeadlineMs > 0 && now() >= s.partDeadlineMs
        val next = if (blockOver) s.questions.indexOfFirst { it is ItemQuestion && it.part > q.part }.takeIf { it > position } else (position + 1).takeIf { it <= s.questions.lastIndex }
        if (next == null) submit() else _state.update { at(it, next) }
    }

    /** A choice marked as it is made: it is fixed, sent to be marked, and the right one is shown before going on. */
    private fun check(part: Int, item: ExerciseItem, optionId: String) {
        val s = _state.value
        val session = s.session ?: return
        val key = answerKey(part, item.id)
        if (s.step != MockStep.PLAYING || key in s.checked || key in s.checking) return
        val answer = ExerciseAnswers.choose(item, emptyList(), optionId)
        _state.update { it.copy(answers = it.answers + (key to answer), checking = it.checking + key, checkMessage = null) }
        viewModelScope.launch {
            try {
                val marked = backend.check(session.id, s.section, MockCheck(part, item.id, answer))
                _state.update { it.copy(checked = it.checked + (key to marked), checking = it.checking - key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // Not marked: the choice is free again, so the learner can make it once more.
                _state.update { it.copy(answers = it.answers - key, checking = it.checking - key, checkMessage = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(answers = it.answers - key, checking = it.checking - key, checkMessage = UNEXPECTED) }
            }
        }
    }

    private fun answer(part: Int, itemId: String, change: (List<String>) -> List<String>) {
        if (_state.value.step != MockStep.PLAYING) return
        val key = answerKey(part, itemId)
        _state.update { it.copy(answers = it.answers + (key to change(it.answers[key].orEmpty()))) }
    }

    /** Sends a recording on its own, so the learner can go on while it travels; sending the stage waits for them all. */
    private fun speak(index: Int, wav: ByteArray) {
        val s = _state.value
        val session = s.session ?: return
        if (s.step != MockStep.PLAYING || s.speak[index] == SpeakStatus.SENDING || s.speak[index] == SpeakStatus.SENT) return
        _state.update { it.copy(speak = it.speak + (index to SpeakStatus.SENDING), speakMessage = null) }
        uploads += viewModelScope.launch {
            try {
                backend.speak(session.id, index, wav)
                _state.update { it.copy(speak = it.speak + (index to SpeakStatus.SENT)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(speak = it.speak + (index to SpeakStatus.FAILED), speakMessage = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(speak = it.speak + (index to SpeakStatus.FAILED), speakMessage = UNEXPECTED) }
            }
        }
    }

    private fun submit() {
        val s = _state.value
        val session = s.session ?: return
        if (s.step != MockStep.PLAYING && s.step != MockStep.SUBMIT_FAILED) return
        _state.update { it.copy(step = MockStep.SUBMITTING, message = null) }
        job = viewModelScope.launch {
            // A recording still on its way is part of the section: wait for it before sending the answers.
            uploads.toList().joinAll()
            uploads.clear()
            val answers = s.questions.filterIsInstance<ItemQuestion>().mapNotNull { q ->
                s.answers[q.key]?.takeIf { ExerciseAnswers.answered(q.item, it) }?.let { PlacementAnswer(q.part, q.item.id, it) }
            }
            try {
                val next = backend.submit(session.id, s.section, MockSubmit(answers)).next
                // A new stage starts clean: its questions are new even where their block number and id repeat the first stage's.
                if (next != null) _state.update { show(it.copy(answers = emptyMap(), plays = emptyMap(), checked = emptyMap(), checking = emptySet()), next) } else moveOn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // The answers stay, so the learner can send them again.
                _state.update { it.copy(step = MockStep.SUBMIT_FAILED, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(step = MockStep.SUBMIT_FAILED, message = UNEXPECTED) }
            }
        }
    }

    /** The section is over: the next one's introduction, or the end of the test. */
    private fun moveOn() {
        val s = _state.value
        if (s.isLastSection) {
            finish()
        } else {
            _state.update { it.copy(step = MockStep.SECTION_INTRO, section = it.section + 1, stage = null, position = 0, deadlineMs = 0, itemDeadlineMs = 0, partDeadlineMs = 0, message = null) }
        }
    }

    private fun finish() {
        val session = _state.value.session ?: return
        _state.update { it.copy(step = MockStep.FINISHING, stage = null, message = null) }
        job = viewModelScope.launch {
            try {
                val result = backend.finish(session.id)
                _state.update { it.copy(step = MockStep.RESULT, result = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = MockStep.FINISH_FAILED, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(step = MockStep.FINISH_FAILED, message = UNEXPECTED) }
            }
        }
    }

    private companion object {
        const val UNEXPECTED = "Something went wrong with the test. Try again."
        const val EMPTY = "This section has no questions yet. Try again in a little while."
    }
}
