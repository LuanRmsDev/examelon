package app.examelon.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

internal actual val currentAdPlatform: AdPlatform = AdPlatform.ANDROID

// TODO: AdMob (Google Mobile Ads SDK for Android: com.google.android.gms:play-services-ads), with an AdView inside AndroidView.
internal actual fun createAdNetwork(): AdNetwork = NoAdNetwork(AdNetworkName.ADMOB)

@Composable
internal actual fun NetworkBanner(unitId: String, modifier: Modifier) = Unit
