package app.examelon.core.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual val currentAdPlatform: AdPlatform = AdPlatform.ANDROID

// TODO: AdMob (Google Mobile Ads SDK for Android: com.google.android.gms:play-services-ads), with an AdView inside AndroidView.
actual fun createAdNetwork(): AdNetwork = NoAdNetwork(AdNetworkName.ADMOB)

@Composable
actual fun NetworkBanner(unitId: String, modifier: Modifier) = Unit
