package app.examelon.core.ads

import app.examelon.core.storage.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

private class MemoryStore(val values: MutableMap<String, String> = mutableMapOf()) : KeyValueStore {
    override fun getString(key: String) = values[key]
    override fun putString(key: String, value: String) { values[key] = value }
    override fun remove(key: String) { values.remove(key) }
}

class AdPolicyTest {
    private var clock = 10 * 86_400_000L
    private val store = MemoryStore()
    private val history = AdHistory(store) { clock }

    private fun policy(platform: AdPlatform = AdPlatform.ANDROID, enabled: Boolean = true, rule: PlacementRule? = PlacementRule("unit-1")): AdPolicy {
        val rules = if (rule == null) emptyMap() else mapOf(AdPlacement.AFTER_RESULT to rule, AdPlacement.HOME_BANNER to rule)
        val on = PlatformAds(enabled, AdNetworkName.ADMOB, rules)
        val off = PlatformAds(false, AdNetworkName.ADSENSE)
        return AdPolicy(AdsConfig(android = on, ios = off, web = off), platform, history) { clock }
    }

    private fun AdPolicy.ask(premium: Boolean = false, consent: AdConsent = AdConsent.PERSONALIZED, busy: Boolean = false) =
        decide(AdPlacement.AFTER_RESULT, premium, consent, busy)

    private fun skipped(reason: SkipReason) = AdDecision.Skip(reason)

    @Test fun showsWhenEverythingAllowsIt() = assertEquals(AdDecision.Show("unit-1"), policy().ask())
    @Test fun aPlatformThatIsOffShowsNothing() = assertEquals(skipped(SkipReason.PLATFORM_OFF), policy(enabled = false).ask())
    @Test fun eachPlatformUsesItsOwnConfig() = assertEquals(skipped(SkipReason.PLATFORM_OFF), policy(platform = AdPlatform.WEB).ask())
    @Test fun premiumLearnersNeverSeeAds() = assertEquals(skipped(SkipReason.PREMIUM), policy().ask(premium = true))
    @Test fun noAdBeforeConsentIsKnown() = assertEquals(skipped(SkipReason.NO_CONSENT), policy().ask(consent = AdConsent.UNKNOWN))
    @Test fun nonPersonalizedConsentStillAllowsAds() = assertEquals(AdDecision.Show("unit-1"), policy().ask(consent = AdConsent.NON_PERSONALIZED))
    @Test fun neverWhileTheLearnerIsBusy() = assertEquals(skipped(SkipReason.LEARNER_BUSY), policy().ask(busy = true))
    @Test fun aPlacementWithoutARuleShowsNothing() = assertEquals(skipped(SkipReason.NOT_CONFIGURED), policy(rule = null).ask())
    @Test fun aDisabledRuleShowsNothing() = assertEquals(skipped(SkipReason.NOT_CONFIGURED), policy(rule = PlacementRule("u", enabled = false)).ask())
    @Test fun aBlankUnitIdShowsNothing() = assertEquals(skipped(SkipReason.NO_UNIT), policy(rule = PlacementRule(" ")).ask())

    @Test
    fun waitsForTheLearnerToFinishSomething() {
        val p = policy(rule = PlacementRule("u", startAfterActions = 2))
        assertEquals(skipped(SkipReason.TOO_EARLY), p.ask())
        history.recordAction(); history.recordAction()
        assertEquals(AdDecision.Show("u"), p.ask())
    }

    @Test
    fun keepsTheMinimumTimeBetweenAds() {
        val p = policy(rule = PlacementRule("u", minSecondsBetween = 120))
        history.recordShown(AdPlacement.AFTER_RESULT)
        clock += 119_000
        assertEquals(skipped(SkipReason.TOO_SOON), p.ask())
        clock += 1_000
        assertEquals(AdDecision.Show("u"), p.ask())
    }

    @Test
    fun stopsAtTheSessionCap() {
        val p = policy(rule = PlacementRule("u", maxPerSession = 2))
        repeat(2) { history.recordShown(AdPlacement.AFTER_RESULT) }
        assertEquals(skipped(SkipReason.SESSION_CAP), p.ask())
    }

    @Test
    fun dailyCapSurvivesARestartAndResetsTomorrow() {
        val rule = PlacementRule("u", maxPerDay = 1)
        history.recordShown(AdPlacement.AFTER_RESULT)
        val afterRestart = AdPolicy(
            AdsConfig(PlatformAds(true, AdNetworkName.ADMOB, mapOf(AdPlacement.AFTER_RESULT to rule)), PlatformAds(false, AdNetworkName.ADMOB), PlatformAds(false, AdNetworkName.ADSENSE)),
            AdPlatform.ANDROID, AdHistory(store) { clock }, { clock },
        )
        assertEquals(skipped(SkipReason.DAILY_CAP), afterRestart.ask())
        clock += 86_400_000L
        assertEquals(AdDecision.Show("u"), afterRestart.ask())
    }
}
