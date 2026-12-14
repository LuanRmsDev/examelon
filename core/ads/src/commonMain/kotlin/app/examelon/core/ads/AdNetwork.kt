package app.examelon.core.ads

/**
 * One ad company's SDK behind a small interface, so the rest of the app never imports AdMob or AdSense.
 * Each platform provides its own through [createAdNetwork]; until one is written, [NoAdNetwork] is used.
 */
interface AdNetwork {
    /** Whose ads these are. */
    val name: AdNetworkName

    /** The learner's choice in the network's consent form. [AdConsent.UNKNOWN] until [start] has run it. */
    val consent: AdConsent

    /** Starts the SDK: runs the consent form if one is needed, then initializes. Called once, never before the app is shown. */
    suspend fun start()

    /** Shows a full-screen ad and returns when it is closed. `false` when none was available. */
    suspend fun showInterstitial(unitId: String): Boolean
}

/** Used while a platform has no SDK wired in: never has consent, never shows anything. */
class NoAdNetwork(override val name: AdNetworkName) : AdNetwork {
    override val consent: AdConsent = AdConsent.UNKNOWN
    override suspend fun start() = Unit
    override suspend fun showInterstitial(unitId: String) = false
}
