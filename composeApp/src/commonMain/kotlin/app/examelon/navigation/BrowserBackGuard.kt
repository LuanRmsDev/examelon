package app.examelon.navigation

import androidx.compose.runtime.Composable

/**
 * While [enabled], the browser's Back button does not leave the screen: it calls [onBack] instead (the test asks "Leave the
 * test?"). Only the web has such a button; elsewhere this does nothing and the system Back key reaches the screen itself.
 */
@Composable
expect fun BrowserBackGuard(enabled: Boolean, onBack: () -> Unit)
