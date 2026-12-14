package app.examelon.feature.speaking

import app.examelon.core.ApiException
import app.examelon.domain.speaking.SpeakingBackend
import app.examelon.shared.api.SpeakingAttemptSummary
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SpeakingHistoryState(
    val loading: Boolean = true,
    val attempts: List<SpeakingAttemptSummary> = emptyList(),
    val message: String? = null,
)

/**
 * The learner's past answers. Plain MVVM (composeApp/CLAUDE.md allows it): two independent actions, no timers and no multi-step flow.
 */
class SpeakingHistoryViewModel(private val backend: SpeakingBackend) : ViewModel() {
    private val _state = MutableStateFlow(SpeakingHistoryState())
    val state: StateFlow<SpeakingHistoryState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(loading = true, message = null) }
        viewModelScope.launch {
            try {
                val attempts = backend.history()
                _state.update { it.copy(loading = false, attempts = attempts) }
            } catch (e: ApiException) {
                _state.update { it.copy(loading = false, message = e.message) }
            }
        }
    }

    /** Erases one answer on the server, then takes it off the list. */
    fun delete(id: String) {
        viewModelScope.launch {
            try {
                backend.deleteAttempt(id)
                _state.update { s -> s.copy(attempts = s.attempts.filterNot { it.id == id }, message = null) }
            } catch (e: ApiException) {
                _state.update { it.copy(message = e.message) }
            }
        }
    }
}
