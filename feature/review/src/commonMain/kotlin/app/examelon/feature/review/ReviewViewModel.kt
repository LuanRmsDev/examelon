package app.examelon.feature.review

import app.examelon.core.ApiException
import app.examelon.domain.review.ReviewBackend
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Loads the review of one finished test. Survives rotation, and the answer is kept so reopening it does not ask again. */
class ReviewViewModel(private val resultId: String, private val backend: ReviewBackend) : ViewModel() {
    private val _state = MutableStateFlow(ReviewState())
    val state: StateFlow<ReviewState> = _state.asStateFlow()

    private var job: Job? = null

    fun onIntent(intent: ReviewIntent) {
        when (intent) {
            ReviewIntent.Load -> load()
            ReviewIntent.ToggleMistakes -> _state.update { it.copy(onlyMistakes = !it.onlyMistakes) }
        }
    }

    private fun load() {
        if (job?.isActive == true || _state.value.review != null) return
        _state.update { it.copy(loading = true, error = null) }
        job = viewModelScope.launch {
            try {
                val review = backend.review(resultId)
                _state.update { it.copy(loading = false, review = review) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { it.copy(loading = false, error = e.message ?: "We could not load this test.") }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "We could not load this test. Try again.") }
            }
        }
    }
}
