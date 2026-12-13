package app.examelon.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal actual val currentAdPlatform: AdPlatform = AdPlatform.WEB

// TODO: AdSense, drawn in a sandboxed iframe from a separate origin (see docs/engineering/ads.md); never a script in this page.
internal actual fun createAdNetwork(): AdNetwork = NoAdNetwork(AdNetworkName.ADSENSE)

@Composable
internal actual fun NetworkBanner(unitId: String, modifier: Modifier) = Unit
