package app.examelon.feature.placement

import app.examelon.core.ApiException
import app.examelon.domain.placement.PlacementBackend
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.PlacementSubmit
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
 * Drives the placement test: intro, start (the server builds it and counts it), the questions one by one, sending the answers,
 * the level. Survives rotation. Scoring and the level are the server's; the app never holds a key.
 */
class PlacementViewModel(
    private val backend: PlacementBackend,
    private val now: () -> Long = { 0L },
) : ViewModel() {
    private val _state = MutableStateFlow(PlacementState())
    val state: StateFlow<PlacementState> = _state.asStateFlow()

    private var job: Job? = null
    private var startedAt = 0L
    private val uploads = mutableListOf<Job>()

    fun onIntent(intent: PlacementIntent) {
        when (intent) {
            PlacementIntent.Start -> start()
            PlacementIntent.Retry -> when (_state.value.step) {
                PlacementStep.SUBMIT_FAILED -> submit()
                PlacementStep.INTRO, PlacementStep.START_FAILED -> start()
                // The plan's limit does not change by asking again.
                PlacementStep.LIMIT_REACHED -> Unit
                // A state the screen reports as broken: begin again from the introduction, with nothing carried over.
                else -> { job?.cancel(); uploads.clear(); _state.value = PlacementState(); start() }
            }
            is PlacementIntent.Choose -> answer(intent.part, intent.item.id) { ExerciseAnswers.choose(intent.item, it, intent.optionId) }
            is PlacementIntent.SetSlot -> answer(intent.part, intent.item.id) { ExerciseAnswers.setSlot(intent.item, it, intent.slot, intent.text) }
            is PlacementIntent.AddPiece -> answer(intent.part, intent.item.id) { ExerciseAnswers.addPiece(it, intent.optionId) }
            is PlacementIntent.RemovePiece -> answer(intent.part, intent.item.id) { ExerciseAnswers.removePiece(it, intent.optionId) }
            PlacementIntent.Next -> if (_state.value.canContinue) advance()
            PlacementIntent.TimeUp -> advance()
            is PlacementIntent.Speak -> speak(intent.index, intent.wav)
            PlacementIntent.Submit -> submit()
            PlacementIntent.KeepEditing -> _state.update { if (it.step == PlacementStep.SUBMIT_FAILED) it.copy(step = PlacementStep.PLAYING, message = null) else it }
        }
    }

    private fun start() {
        val step = _state.value.step
        if (step != PlacementStep.INTRO && step != PlacementStep.START_FAILED) return
        _state.update { it.copy(step = PlacementStep.STARTING, message = null) }
        job?.cancel()
        job = viewModelScope.launch {
            try {
                val session = backend.start()
                startedAt = now()
                val first = PlacementState(step = PlacementStep.PLAYING, session = session)
                // A test with nothing to ask cannot be played: say so instead of showing an empty screen.
                val firstQuestion = first.current
                if (firstQuestion == null) {
                    _state.update { it.copy(step = PlacementStep.START_FAILED, message = EMPTY) }
                } else {
                    _state.update { first.copy(deadlineMs = startedAt + firstQuestion.seconds * 1000L) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = if (e.planLimit) PlacementStep.LIMIT_REACHED else PlacementStep.START_FAILED, message = e.message) }
            } catch (e: Exception) {
                // An answer the app cannot read must not leave the screen loading for ever.
                _state.update { it.copy(step = PlacementStep.START_FAILED, message = UNEXPECTED) }
            }
        }
    }

    private fun answer(part: Int, itemId: String, change: (List<String>) -> List<String>) {
        if (_state.value.step != PlacementStep.PLAYING) return
        val key = answerKey(part, itemId)
        _state.update { it.copy(answers = it.answers + (key to change(it.answers[key].orEmpty()))) }
    }

    private fun advance() { if (_state.value.isLast) submit() else move(1) }

    /** On to the next question, whose time starts now. Never back. */
    private fun move(by: Int) {
        if (_state.value.step != PlacementStep.PLAYING) return
        _state.update {
            val position = (it.position + by).coerceIn(0, it.questions.lastIndex.coerceAtLeast(0))
            it.copy(position = position, deadlineMs = now() + (it.questions.getOrNull(position)?.seconds ?: 0) * 1000L)
        }
    }

    /** Sends a recording on its own, so the learner can go on while it travels; sending the test waits for them all. */
    private fun speak(index: Int, wav: ByteArray) {
        val s = _state.value
        val session = s.session ?: return
        if (s.step != PlacementStep.PLAYING || s.speak[index] == SpeakStatus.SENDING || s.speak[index] == SpeakStatus.SENT) return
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
        if (s.step != PlacementStep.PLAYING && s.step != PlacementStep.SUBMIT_FAILED) return
        _state.update { it.copy(step = PlacementStep.SUBMITTING, message = null) }
        job = viewModelScope.launch {
            // A recording still on its way is part of the test: wait for it before sending the answers.
            uploads.toList().joinAll()
            uploads.clear()
            val seconds = ((now() - startedAt) / 1000).toInt().coerceAtLeast(0)
            val answers = s.questions.filterIsInstance<ExerciseQuestion>().mapNotNull { q ->
                s.answers[q.key]?.takeIf { ExerciseAnswers.answered(q.item, it) }?.let { PlacementAnswer(q.part, q.item.id, it) }
            }
            try {
                val result = backend.submit(session.id, PlacementSubmit(answers, seconds))
                _state.update { it.copy(step = PlacementStep.RESULT, result = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // The answers stay, so the learner can send them again.
                _state.update { it.copy(step = PlacementStep.SUBMIT_FAILED, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(step = PlacementStep.SUBMIT_FAILED, message = UNEXPECTED) }
            }
        }
    }

    private companion object {
        const val UNEXPECTED = "Something went wrong with the test. Try again."
        const val EMPTY = "The test has no questions yet. Try again in a little while."
    }
}
