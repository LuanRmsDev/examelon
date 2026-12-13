package app.examelon.placement

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.examelon.core.ApiException
import app.examelon.exercises.ExerciseAnswers
import app.examelon.shared.api.PlacementAnswer
import app.examelon.shared.api.PlacementSubmit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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

    fun onIntent(intent: PlacementIntent) {
        when (intent) {
            PlacementIntent.Start -> start()
            PlacementIntent.Retry -> when (_state.value.step) {
                PlacementStep.SUBMIT_FAILED -> submit()
                else -> start()
            }
            is PlacementIntent.Choose -> answer(intent.part, intent.item.id) { ExerciseAnswers.choose(intent.item, it, intent.optionId) }
            is PlacementIntent.SetSlot -> answer(intent.part, intent.item.id) { ExerciseAnswers.setSlot(intent.item, it, intent.slot, intent.text) }
            is PlacementIntent.AddPiece -> answer(intent.part, intent.item.id) { ExerciseAnswers.addPiece(it, intent.optionId) }
            is PlacementIntent.RemovePiece -> answer(intent.part, intent.item.id) { ExerciseAnswers.removePiece(it, intent.optionId) }
            PlacementIntent.Previous -> move(-1)
            PlacementIntent.Next -> move(1)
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
                _state.update { PlacementState(step = PlacementStep.PLAYING, session = session) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = PlacementStep.START_FAILED, message = e.message) }
            }
        }
    }

    private fun answer(part: Int, itemId: String, change: (List<String>) -> List<String>) {
        if (_state.value.step != PlacementStep.PLAYING) return
        val key = answerKey(part, itemId)
        _state.update { it.copy(answers = it.answers + (key to change(it.answers[key].orEmpty()))) }
    }

    private fun move(by: Int) {
        val s = _state.value
        if (s.step == PlacementStep.PLAYING) _state.update { it.copy(position = (it.position + by).coerceIn(0, it.questions.lastIndex.coerceAtLeast(0))) }
    }

    private fun submit() {
        val s = _state.value
        val session = s.session ?: return
        if (s.step != PlacementStep.PLAYING && s.step != PlacementStep.SUBMIT_FAILED) return
        _state.update { it.copy(step = PlacementStep.SUBMITTING, message = null) }
        job = viewModelScope.launch {
            val seconds = ((now() - startedAt) / 1000).toInt().coerceAtLeast(0)
            val answers = s.questions.mapNotNull { q ->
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
            }
        }
    }
}
