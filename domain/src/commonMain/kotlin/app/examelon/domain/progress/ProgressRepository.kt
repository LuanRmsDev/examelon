package app.examelon.domain.progress

import app.examelon.shared.api.ProgressResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The learner's level and test results as the server last said it, for the whole app. `null` until the first answer, and again
 * after signing out, so one account's level is never shown to the next.
 */
class ProgressRepository(private val backend: ProgressBackend) {
    private val _progress = MutableStateFlow<ProgressResponse?>(null)
    val progress: StateFlow<ProgressResponse?> = _progress.asStateFlow()

    /** Asks the server. Throws [app.examelon.core.ApiException] when it cannot; the last answer is kept then. */
    suspend fun refresh() {
        _progress.value = backend.progress()
    }

    fun clear() {
        _progress.value = null
    }
}
