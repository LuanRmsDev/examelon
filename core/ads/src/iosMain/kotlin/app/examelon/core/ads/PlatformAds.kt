package app.examelon.core.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual val currentAdPlatform: AdPlatform = AdPlatform.IOS

// TODO: AdMob (Google Mobile Ads SDK for iOS through CocoaPods or Swift Package Manager), with a GADBannerView inside UIKitView.
actual fun createAdNetwork(): AdNetwork = NoAdNetwork(AdNetworkName.ADMOB)

@Composable
actual fun NetworkBanner(unitId: String, modifier: Modifier) = Unit
