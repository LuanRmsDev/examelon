@file:OptIn(ExperimentalWasmJsInterop::class)

package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import kotlin.js.ExperimentalWasmJsInterop

/**
 * The navigation library answers the browser's Back by popping the screen, so the screen never gets to ask. A listener that
 * runs before the library's stops that event and puts the history entry back; each press only bumps a counter, which
 * [BrowserBackGuard] reads. One extra history entry (a copy of the current one) is what Back lands on while the guard is on,
 * so the library sees the same state as now and changes nothing.
 */
@JsFun(
    """() => {
        if (window.__examelonBackGuard) return;
        window.__examelonBackCount = 0;
        const handler = (e) => {
            e.stopImmediatePropagation();
            window.history.pushState(window.history.state, '', window.location.href);
            window.__examelonBackCount += 1;
        };
        window.addEventListener('popstate', handler, true);
        window.__examelonBackGuard = handler;
        window.history.pushState(window.history.state, '', window.location.href);
    }""",
)
private external fun installGuard()

@JsFun("() => { if (window.__examelonBackGuard) { window.removeEventListener('popstate', window.__examelonBackGuard, true); window.__examelonBackGuard = null; } }")
private external fun removeGuard()

@JsFun("() => window.__examelonBackCount || 0")
private external fun backCount(): Int

@Composable
actual fun BrowserBackGuard(enabled: Boolean, onBack: () -> Unit) {
    val latest = rememberUpdatedState(onBack)
    DisposableEffect(enabled) {
        if (enabled) installGuard()
        onDispose { removeGuard() }
    }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var seen = backCount()
        while (true) {
            delay(100)
            val now = backCount()
            if (now != seen) { seen = now; latest.value() }
        }
    }
}
