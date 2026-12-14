package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController

@Composable
actual fun rememberAppUriHandler(): UriHandler {
    val default = LocalUriHandler.current
    return remember(default) {
        object : UriHandler {
            override fun openUri(uri: String) {
                val url = NSURL.URLWithString(uri)
                val top = topViewController()
                if (opensInApp(uri) && url != null && top != null) top.presentViewController(SFSafariViewController(url), animated = true, completion = null)
                else default.openUri(uri)
            }
        }
    }
}

/** The screen on top, so the browser is presented over whatever is showing (a dialog included). */
private fun topViewController(): UIViewController? {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}
