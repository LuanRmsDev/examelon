package app.examelon.navigation

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler

@Composable
actual fun rememberAppUriHandler(): UriHandler {
    val context = LocalContext.current
    val default = LocalUriHandler.current
    return remember(context, default) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (opensInApp(uri)) CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, Uri.parse(uri))
                else default.openUri(uri)
            }
        }
    }
}
