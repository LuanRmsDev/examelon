package app.examelon.feature.progress

import app.examelon.core.ApiException
import app.examelon.domain.progress.ProgressRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The learner's level and tests, one instance for the whole app. The answer itself lives in [ProgressRepository]. */
class ProgressViewModel(private val repository: ProgressRepository) : ViewModel() {
    private val _state = MutableStateFlow(ProgressState(progress = repository.progress.value))
    val state: StateFlow<ProgressState> = _state.asStateFlow()

    private var job: Job? = null

    fun onIntent(intent: ProgressIntent) {
        when (intent) {
            ProgressIntent.Load -> load()
            ProgressIntent.Clear -> {
                job?.cancel()
                repository.clear()
                _state.value = ProgressState()
            }
        }
    }

    private fun load() {
        if (job?.isActive == true) return
        _state.update { it.copy(loading = true, failed = false) }
        job = viewModelScope.launch {
            try {
                repository.refresh()
                _state.value = ProgressState(progress = repository.progress.value)
            } catch (e: ApiException) {
                // Keep what we knew: a dropped connection does not erase a level.
                _state.update { it.copy(progress = repository.progress.value, loading = false, failed = true) }
            }
        }
    }
}
