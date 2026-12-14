package app.examelon.di

import app.examelon.core.ads.Entitlements
import app.examelon.domain.plan.PlanRepository
import app.examelon.shared.api.PlanNames

/**
 * The ads' view of the plan. Until the server has answered nothing is known, and the ads stay off: a premium learner must
 * never be shown one by mistake.
 */
class ServerEntitlements(private val repository: PlanRepository) : Entitlements {
    override val adFree: Boolean get() = repository.plan.value?.plan == PlanNames.PREMIUM
    override val known: Boolean get() = repository.plan.value != null
}
