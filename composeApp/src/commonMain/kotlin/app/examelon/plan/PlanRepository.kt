package app.examelon.plan

import app.examelon.ads.Entitlements
import app.examelon.shared.api.PlanNames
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

/**
 * The ads' view of the plan. Until the server has answered nothing is known, and the ads stay off: a premium learner must
 * never be shown one by mistake.
 */
class ServerEntitlements(private val repository: PlanRepository) : Entitlements {
    override val adFree: Boolean get() = repository.plan.value?.plan == PlanNames.PREMIUM
    override val known: Boolean get() = repository.plan.value != null
}
