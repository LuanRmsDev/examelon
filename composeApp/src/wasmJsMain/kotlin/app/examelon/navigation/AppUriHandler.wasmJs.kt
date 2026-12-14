package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler

/** The browser already is the browser: links open as usual. */
@Composable
actual fun rememberAppUriHandler(): UriHandler = LocalUriHandler.current
