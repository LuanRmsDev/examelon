package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.UriHandler

/**
 * The link opener for the whole app. Our own legal pages (`AppConfig.LEGAL_URL`) open in the platform's in-app browser
 * (Custom Tabs on Android, Safari View Controller on iOS) so the learner never leaves the app; every other link, and every
 * link on the web, goes to the default handler. Screens keep calling `LocalUriHandler.current.openUri`.
 */
@Composable
expect fun rememberAppUriHandler(): UriHandler

/** True for the pages that open inside the app. Only our own addresses qualify: an arbitrary link must leave the app. */
internal fun opensInApp(url: String): Boolean =
    url == app.examelon.core.AppConfig.LEGAL_URL || url.startsWith(app.examelon.core.AppConfig.LEGAL_URL + "/")
