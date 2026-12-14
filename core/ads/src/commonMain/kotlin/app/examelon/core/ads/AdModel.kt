package app.examelon.core.ads

/** Where the app runs. Each platform has its own ad network, its own ad units and its own rules. */
enum class AdPlatform { ANDROID, IOS, WEB }

/** The company that serves the ads on a platform: AdMob in the Android and iOS apps, AdSense on the web. */
enum class AdNetworkName { ADMOB, ADSENSE }

enum class AdFormat { BANNER, INTERSTITIAL, REWARDED }

/**
 * Every spot in the app where an ad may ever appear. A spot that is not listed here cannot show an ad, which is how
 * the learner is protected: there is no placement during an exam, a recording or an audio clip.
 * Add a placement here first, then give it a rule per platform in [AppAds].
 */
enum class AdPlacement(val format: AdFormat) {
    HOME_BANNER(AdFormat.BANNER),
    TESTS_BANNER(AdFormat.BANNER),
    PRACTICE_BANNER(AdFormat.BANNER),
    RESULT_BANNER(AdFormat.BANNER),

    /** Full screen, between two exercises. The only placement meant to interrupt, so it is the one with frequency limits. */
    AFTER_RESULT(AdFormat.INTERSTITIAL),
}

/** What the learner agreed to in the network's consent form (GDPR and similar). No ad is requested before it is known. */
enum class AdConsent { UNKNOWN, PERSONALIZED, NON_PERSONALIZED }
