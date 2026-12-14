package app.examelon.domain.plan

import app.examelon.shared.api.PlanResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The learner's plan as the server last said it, for the whole app. The server decides and enforces; this only holds the
 * answer so screens can show it and the ads can stay off for a premium learner. `null` until the first answer, and again
 * after signing out, so one account's plan is never shown to the next.
 */
class PlanRepository(private val backend: PlanBackend) {
    private val _plan = MutableStateFlow<PlanResponse?>(null)
    val plan: StateFlow<PlanResponse?> = _plan.asStateFlow()

    /** Asks the server. Throws [app.examelon.core.ApiException] when it cannot; the last answer is kept then. */
    suspend fun refresh() {
        _plan.value = backend.plan()
    }

    fun clear() {
        _plan.value = null
    }
}
