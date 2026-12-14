package app.examelon.core.ads

/**
 * How and when one placement shows an ad. A blank [unitId] or `enabled = false` switches the placement off.
 *
 * The limits are for full-screen placements; a banner normally leaves them all at their defaults.
 */
data class PlacementRule(
    /** The ad unit made in AdMob (Android, iOS) or AdSense (web). Ids are public, not secrets. */
    val unitId: String,
    val enabled: Boolean = true,
    /** At least this long since the same placement last showed, in seconds. */
    val minSecondsBetween: Int = 0,
    /** At most this many in one app session. `null`: no limit. */
    val maxPerSession: Int? = null,
    /** At most this many per day (UTC) on this device. `null`: no limit. */
    val maxPerDay: Int? = null,
    /** Show nothing until the learner finished this many things (exercises, tests) in the session. */
    val startAfterActions: Int = 0,
)

/** Everything one platform decides about ads: a master switch, its network and a rule per placement. */
data class PlatformAds(
    val enabled: Boolean,
    val network: AdNetworkName,
    val rules: Map<AdPlacement, PlacementRule> = emptyMap(),
)

/** The three platforms side by side, so each can be tuned without touching the others. */
data class AdsConfig(val android: PlatformAds, val ios: PlatformAds, val web: PlatformAds) {
    fun of(platform: AdPlatform): PlatformAds = when (platform) {
        AdPlatform.ANDROID -> android
        AdPlatform.IOS -> ios
        AdPlatform.WEB -> web
    }
}

/**
 * The ad setup of the app. **Every platform is off**: nothing is requested and nothing is drawn until you set `enabled = true`
 * and fill in real ad unit ids. Use the test ad units that Google publishes while developing, never your live ones, and
 * read `docs/engineering/ads.md` before switching the web on.
 */
val AppAds = AdsConfig(
    android = PlatformAds(
        enabled = false,
        network = AdNetworkName.ADMOB,
        rules = mapOf(
            // AdPlacement.HOME_BANNER to PlacementRule(unitId = "ca-app-pub-XXXX/YYYY"),
            // AdPlacement.AFTER_RESULT to PlacementRule(unitId = "ca-app-pub-XXXX/ZZZZ", minSecondsBetween = 180, maxPerSession = 3, startAfterActions = 2),
        ),
    ),
    ios = PlatformAds(
        enabled = false,
        network = AdNetworkName.ADMOB,
    ),
    web = PlatformAds(
        enabled = false,
        network = AdNetworkName.ADSENSE,
    ),
)
