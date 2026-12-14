package app.examelon.feature.plan

import app.examelon.core.ApiException
import app.examelon.domain.plan.PlanRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The learner's plan, one instance for the whole app. The answer itself lives in [PlanRepository]. */
class PlanViewModel(private val repository: PlanRepository) : ViewModel() {
    private val _state = MutableStateFlow(PlanState(plan = repository.plan.value))
    val state: StateFlow<PlanState> = _state.asStateFlow()

    private var job: Job? = null

    fun onIntent(intent: PlanIntent) {
        when (intent) {
            PlanIntent.Load -> load()
            PlanIntent.Clear -> {
                job?.cancel()
                repository.clear()
                _state.value = PlanState()
            }
        }
    }

    private fun load() {
        if (job?.isActive == true) return
        _state.update { it.copy(loading = true, failed = false) }
        job = viewModelScope.launch {
            try {
                repository.refresh()
                _state.value = PlanState(plan = repository.plan.value)
            } catch (e: ApiException) {
                // Keep what we knew: a learner who was premium a minute ago is not downgraded by a dropped connection.
                _state.update { it.copy(plan = repository.plan.value, loading = false, failed = true) }
            }
        }
    }
}
