package app.examelon.core.ads

import app.examelon.core.storage.KeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private class FakeNetwork(override var consent: AdConsent = AdConsent.PERSONALIZED, val fill: Boolean = true) : AdNetwork {
    override val name = AdNetworkName.ADMOB
    var started = 0
    val shown = mutableListOf<String>()
    override suspend fun start() { started++ }
    override suspend fun showInterstitial(unitId: String): Boolean { shown += unitId; return fill }
}

class AdManagerTest {
    private val memory = mutableMapOf<String, String>()
    private val store = object : KeyValueStore {
        override fun getString(key: String) = memory[key]
        override fun putString(key: String, value: String) { memory[key] = value }
        override fun remove(key: String) { memory.remove(key) }
    }
    private val history = AdHistory(store) { 0L }
    private val rules = mapOf(
        AdPlacement.HOME_BANNER to PlacementRule("banner"),
        AdPlacement.AFTER_RESULT to PlacementRule("full", maxPerSession = 1),
    )
    private val config = AdsConfig(PlatformAds(true, AdNetworkName.ADMOB, rules), PlatformAds(false, AdNetworkName.ADMOB), PlatformAds(false, AdNetworkName.ADSENSE))

    private fun manager(network: AdNetwork, adFree: Boolean = false) =
        AdManager(AdPolicy(config, AdPlatform.ANDROID, history) { 0L }, network, object : Entitlements { override val adFree = adFree }, history)

    @Test
    fun noAdUntilThePlanIsKnown() = runTest {
        val network = FakeNetwork()
        val unknown = AdManager(AdPolicy(config, AdPlatform.ANDROID, history) { 0L }, network, object : Entitlements { override val adFree = false; override val known = false }, history)
        assertNull(unknown.bannerUnit(AdPlacement.HOME_BANNER))
        assertFalse(unknown.showInterstitial(AdPlacement.AFTER_RESULT))
        unknown.start()
        assertEquals(0, network.started, "no SDK, no consent form, before we know the learner is not premium")
    }

    @Test fun aBannerGetsItsUnitWhenAllowed() = assertEquals("banner", manager(FakeNetwork()).bannerUnit(AdPlacement.HOME_BANNER))
    @Test fun noBannerWithoutConsent() = assertNull(manager(FakeNetwork(AdConsent.UNKNOWN)).bannerUnit(AdPlacement.HOME_BANNER))
    @Test fun noBannerForPremium() = assertNull(manager(FakeNetwork(), adFree = true).bannerUnit(AdPlacement.HOME_BANNER))
    @Test fun aBannerPlacementCannotBeShownAsInterstitial() = runTest { assertFailsWith<IllegalArgumentException> { manager(FakeNetwork()).showInterstitial(AdPlacement.HOME_BANNER) } }

    @Test
    fun interstitialIsCountedOnlyWhenItWasShown() = runTest {
        val network = FakeNetwork(fill = false)
        val m = manager(network)
        assertFalse(m.showInterstitial(AdPlacement.AFTER_RESULT))
        assertEquals(0, history.shownThisSession(AdPlacement.AFTER_RESULT))
    }

    @Test
    fun interstitialStopsAtItsCap() = runTest {
        val network = FakeNetwork()
        val m = manager(network)
        assertTrue(m.showInterstitial(AdPlacement.AFTER_RESULT))
        assertFalse(m.showInterstitial(AdPlacement.AFTER_RESULT))
        assertEquals(listOf("full"), network.shown)
    }

    @Test
    fun premiumLearnersNeverStartTheSdk() = runTest {
        val network = FakeNetwork()
        manager(network, adFree = true).start()
        assertEquals(0, network.started)
        manager(network).start()
        assertEquals(1, network.started)
    }
}
