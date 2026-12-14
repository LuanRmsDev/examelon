@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalBrowserHistoryApi::class)


package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavHostController
import androidx.navigation.bindToBrowserNavigation
import kotlin.js.ExperimentalWasmJsInterop

@JsFun("() => window.location.hash")
private external fun currentHash(): String

@JsFun("() => window.history.replaceState(null, '', window.location.pathname + window.location.search)")
private external fun clearHash()

actual fun resetBrowserAddress() = clearHash()

@Composable
actual fun BindBrowserHistory(navController: NavHostController) {
    LaunchedEffect(navController) {
        // The library only restores the page from the address when it writes the address itself (a class name), so with
        // readable addresses that step is ours: a refresh or a shared link opens the screen the address names.
        val start = routeForAddress(currentHash())
        if (start != null && start != HomeRoute) {
            if (start is TestsRoute || start is PracticeRoute || start is ProfileRoute) navController.openTabRoute(start) else navController.navigate(start)
        }
        navController.bindToBrowserNavigation { entry -> webAddress(entry.destination) }
    }
}
