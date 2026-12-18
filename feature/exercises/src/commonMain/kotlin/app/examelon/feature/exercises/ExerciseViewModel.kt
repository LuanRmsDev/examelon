package app.examelon.feature.exercises

import app.examelon.core.ApiException
import app.examelon.domain.exercises.ExerciseBackend
import app.examelon.domain.exercises.SET_PAGE_SIZE
import app.examelon.shared.api.AnswerSubmission
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit
import app.examelon.shared.exercise.ExerciseAnswers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives one exercise session for a skill: choose a task type (a topic), then a set (filtered by level), answer its items one by one,
 * send the answers, read the review. Survives rotation. Scoring happens on the server; the app never holds a key.
 */
class ExerciseViewModel(
    private val skill: ExerciseSkill,
    private val backend: ExerciseBackend,
    private val pageSize: Int = SET_PAGE_SIZE,
    private val now: () -> Long = { 0L },
) : ViewModel() {
    private val _state = MutableStateFlow(ExerciseState(skill))
    val state: StateFlow<ExerciseState> = _state.asStateFlow()

    private var seed: Long? = null
    private var nextOffset: Int? = null
    private var listJob: Job? = null
    private var setJob: Job? = null
    private var startedAt = 0L
    private var opened = false
    private var lastSetId: String? = null

    fun onIntent(intent: ExerciseIntent) {
        when (intent) {
            ExerciseIntent.Open -> open()
            is ExerciseIntent.SetTopic -> chooseTopic(intent.topic)
            is ExerciseIntent.SetLevel -> filter { it.copy(level = intent.level) }
            ExerciseIntent.LoadMore -> loadPage()
            is ExerciseIntent.StartSet -> start(intent.id)
            ExerciseIntent.Reload -> when (_state.value.step) {
                ExerciseStep.LOAD_FAILED -> lastSetId?.let(::start)
                ExerciseStep.SUBMIT_FAILED -> submit()
                else -> if (_state.value.topic == null) loadFacets() else reloadList()
            }
            ExerciseIntent.KeepEditing -> _state.update { if (it.step == ExerciseStep.SUBMIT_FAILED) it.copy(step = ExerciseStep.PLAYING, message = null) else it }
            is ExerciseIntent.Choose -> answer(intent.item.id) { ExerciseAnswers.choose(intent.item, it, intent.optionId) }
            is ExerciseIntent.SetSlot -> answer(intent.item.id) { ExerciseAnswers.setSlot(intent.item, it, intent.slot, intent.text) }
            is ExerciseIntent.AddPiece -> answer(intent.item.id) { ExerciseAnswers.addPiece(it, intent.optionId) }
            is ExerciseIntent.RemovePiece -> answer(intent.item.id) { ExerciseAnswers.removePiece(it, intent.optionId) }
            ExerciseIntent.Previous -> move(-1)
            ExerciseIntent.Next -> move(1)
            ExerciseIntent.Submit -> submit()
            ExerciseIntent.BackToList -> backToList()
        }
    }

    private fun open() {
        if (opened) return
        opened = true
        loadFacets()
    }

    /** The task types (topics) with their counts and exams: the first thing the learner chooses from. */
    private fun loadFacets() {
        _state.update { it.copy(message = null) }
        viewModelScope.launch {
            try {
                val facets = backend.facets(skill)
                _state.update { it.copy(facets = facets) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(message = e.message) }
            }
        }
    }

    /** A task type was chosen (its sets load), or null: back to the task types. */
    private fun chooseTopic(topic: String?) {
        if (topic == null) {
            listJob?.cancel()
            nextOffset = null
            _state.update { it.copy(topic = null, sets = emptyList(), total = 0, canLoadMore = false, loadingList = false, listLoaded = false, message = null) }
        } else {
            filter { it.copy(topic = topic) }
        }
    }

    private fun filter(change: (ExerciseState) -> ExerciseState) {
        _state.update(change)
        reloadList()
    }

    private fun reloadList() {
        seed = null
        nextOffset = 0
        _state.update { it.copy(sets = emptyList(), total = 0, canLoadMore = false, message = null) }
        loadPage()
    }

    private fun loadPage() {
        val offset = nextOffset ?: return
        if (_state.value.loadingList) return
        _state.update { it.copy(loadingList = true, message = null) }
        listJob?.cancel()
        listJob = viewModelScope.launch {
            val s = _state.value
            try {
                val page = backend.sets(skill, s.topic, s.level, seed, offset, pageSize)
                seed = page.seed
                nextOffset = page.nextOffset
                _state.update { it.copy(sets = it.sets + page.sets, total = page.total, canLoadMore = page.nextOffset != null, loadingList = false, listLoaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loadingList = false, listLoaded = true, message = e.message) }
            }
        }
    }

    private fun start(id: String) {
        lastSetId = id
        setJob?.cancel()
        _state.update { it.copy(step = ExerciseStep.LOADING, message = null) }
        setJob = viewModelScope.launch {
            try {
                val set = backend.set(id)
                startedAt = now()
                _state.update { it.copy(step = ExerciseStep.PLAYING, set = set, index = 0, answers = emptyMap(), result = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(step = ExerciseStep.LOAD_FAILED, message = e.message) }
            }
        }
    }

    private fun answer(itemId: String, change: (List<String>) -> List<String>) {
        if (_state.value.step != ExerciseStep.PLAYING) return
        _state.update { it.copy(answers = it.answers + (itemId to change(it.answers[itemId].orEmpty()))) }
    }

    private fun move(by: Int) {
        val s = _state.value
        val last = s.set?.items?.lastIndex ?: return
        if (s.step == ExerciseStep.PLAYING) _state.update { it.copy(index = (it.index + by).coerceIn(0, last)) }
    }

    private fun submit() {
        val s = _state.value
        val set = s.set ?: return
        if (s.step != ExerciseStep.PLAYING && s.step != ExerciseStep.SUBMIT_FAILED) return
        _state.update { it.copy(step = ExerciseStep.SUBMITTING, message = null) }
        setJob = viewModelScope.launch {
            val seconds = ((now() - startedAt) / 1000).toInt().coerceAtLeast(0)
            val answers = set.items.mapNotNull { item -> s.answers[item.id]?.takeIf { ExerciseAnswers.answered(item, it) }?.let { AnswerSubmission(item.id, it) } }
            try {
                val result = backend.submit(set.summary.id, ExerciseSubmit("practice", answers, seconds))
                _state.update { it.copy(step = ExerciseStep.RESULT, result = result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // The answers stay, so the learner can send them again.
                _state.update { it.copy(step = ExerciseStep.SUBMIT_FAILED, message = e.message) }
            }
        }
    }

    private fun backToList() {
        setJob?.cancel()
        _state.update { it.copy(step = ExerciseStep.CHOOSE, set = null, index = 0, answers = emptyMap(), result = null, message = null) }
    }
}
