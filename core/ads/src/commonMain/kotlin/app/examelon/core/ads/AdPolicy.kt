package app.examelon.core.ads

/** Why no ad is shown. Useful in logs and tests; the learner never sees it. */
enum class SkipReason {
    PLATFORM_OFF, PREMIUM, NO_CONSENT, LEARNER_BUSY, NOT_CONFIGURED, NO_UNIT,
    TOO_EARLY, TOO_SOON, SESSION_CAP, DAILY_CAP,
}

sealed interface AdDecision {
    data class Show(val unitId: String) : AdDecision
    data class Skip(val reason: SkipReason) : AdDecision
}

/**
 * The one place that decides whether an ad may be shown, from the config of the current platform. Pure rules, no SDK, no
 * Compose: it can be tested with a fake clock. The order of the checks is the order of importance: switches first, the
 * learner's state next, then the placement's own limits.
 */
class AdPolicy(
    private val config: AdsConfig,
    private val platform: AdPlatform,
    private val history: AdHistory,
    private val now: () -> Long,
) {
    /**
     * @param premium the learner has a plan that removes ads.
     * @param busy the learner is in the middle of something an ad must not interrupt (a timed test, a recording, a clip playing).
     */
    fun decide(placement: AdPlacement, premium: Boolean, consent: AdConsent, busy: Boolean = false): AdDecision {
        val ads = config.of(platform)
        if (!ads.enabled) return skip(SkipReason.PLATFORM_OFF)
        if (premium) return skip(SkipReason.PREMIUM)
        if (consent == AdConsent.UNKNOWN) return skip(SkipReason.NO_CONSENT)
        if (busy) return skip(SkipReason.LEARNER_BUSY)
        val rule = ads.rules[placement]?.takeIf { it.enabled } ?: return skip(SkipReason.NOT_CONFIGURED)
        if (rule.unitId.isBlank()) return skip(SkipReason.NO_UNIT)
        if (history.actionsThisSession < rule.startAfterActions) return skip(SkipReason.TOO_EARLY)
        history.lastShownAt(placement)?.let { if (now() - it < rule.minSecondsBetween * 1000L) return skip(SkipReason.TOO_SOON) }
        rule.maxPerSession?.let { if (history.shownThisSession(placement) >= it) return skip(SkipReason.SESSION_CAP) }
        rule.maxPerDay?.let { if (history.shownToday(placement) >= it) return skip(SkipReason.DAILY_CAP) }
        return AdDecision.Show(rule.unitId)
    }

    private fun skip(reason: SkipReason) = AdDecision.Skip(reason)
}
