package app.examelon.core.ads

/**
 * What screens use. It asks [AdPolicy] and only then touches the network: a screen never decides on its own, and
 * never knows which company serves the ad.
 *
 * - A banner: call [bannerUnit]; draw it with `AdBanner(unitId)` when it is not null.
 * - An interstitial: call [showInterstitial] at a natural pause (after a result), never while the learner is busy.
 * - Call [recordAction] when the learner finishes an exercise or a test, so `startAfterActions` can count.
 */
class AdManager(
    private val policy: AdPolicy,
    private val network: AdNetwork,
    private val entitlements: Entitlements,
    private val history: AdHistory,
) {
    /** Starts the network. Does nothing for a premium learner, or before the plan is known, so no SDK or consent form runs for them. */
    suspend fun start() {
        if (entitlements.known && !entitlements.adFree) network.start()
    }

    /** The unit to draw in a banner [placement], or `null` for no ad. */
    fun bannerUnit(placement: AdPlacement, busy: Boolean = false): String? {
        require(placement.format == AdFormat.BANNER) { "$placement is not a banner" }
        return (decide(placement, busy) as? AdDecision.Show)?.unitId
    }

    /** Shows the full-screen ad of [placement] if the rules allow it. Returns whether one was shown. */
    suspend fun showInterstitial(placement: AdPlacement, busy: Boolean = false): Boolean {
        require(placement.format == AdFormat.INTERSTITIAL) { "$placement is not an interstitial" }
        val unitId = (decide(placement, busy) as? AdDecision.Show)?.unitId ?: return false
        val shown = network.showInterstitial(unitId)
        if (shown) history.recordShown(placement)
        return shown
    }

    fun recordAction() = history.recordAction()

    private fun decide(placement: AdPlacement, busy: Boolean) =
        policy.decide(placement, premium = entitlements.adFree || !entitlements.known, consent = network.consent, busy = busy)
}
