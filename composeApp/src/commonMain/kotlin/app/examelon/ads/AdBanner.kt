package app.examelon.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Draws the banner for [unitId], or nothing when it is `null` (no ad allowed). Get the id from [AdManager.bannerUnit]. */
@Composable
fun AdBanner(unitId: String?, modifier: Modifier = Modifier) {
    if (unitId != null) NetworkBanner(unitId, modifier)
}

/** The platform's banner view (an AdMob `AdView`, an AdSense frame). Platforms without one yet draw nothing. */
@Composable
internal expect fun NetworkBanner(unitId: String, modifier: Modifier)

/** The platform this build runs on. */
internal expect val currentAdPlatform: AdPlatform

/** The platform's ad SDK behind [AdNetwork]. */
internal expect fun createAdNetwork(): AdNetwork
