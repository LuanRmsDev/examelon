@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalTestApi::class)


package app.examelon.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.test.Test
import kotlin.test.assertEquals

@JsFun("() => window.location.hash")
private external fun hash(): String

@JsFun("(h) => window.history.replaceState(null, '', window.location.pathname + h)")
private external fun setAddress(h: String)

/** The real thing in a real browser: what the address bar shows, and what a shared link opens. */
class BrowserAddressTest {
    @Test
    fun theAddressBarShowsAReadableNameNotTheClassName() = runComposeUiTest {
        setAddress("")
        setContent {
            val nav = rememberNavController()
            BindBrowserHistory(nav)
            NavHost(nav, startDestination = HomeRoute) {
                composable<HomeRoute> { Text("home") }
                composable<ListenRepeatRoute> { Text("listen and repeat") }
            }
            LaunchedEffect(Unit) { nav.navigate(ListenRepeatRoute) }
        }
        waitUntil(timeoutMillis = 5_000) { hash() == "#/listen-repeat" }
        assertEquals("#/listen-repeat", hash())
    }

    @Test
    fun aSharedLinkOpensThatScreen() = runComposeUiTest {
        setAddress("#/listen-repeat")
        setContent {
            val nav = rememberNavController()
            BindBrowserHistory(nav)
            NavHost(nav, startDestination = HomeRoute) {
                composable<HomeRoute> { Text("home") }
                composable<ListenRepeatRoute> { Text("listen and repeat") }
            }
        }
        waitUntil(timeoutMillis = 5_000) { hash() == "#/listen-repeat" }
        onNodeWithText("listen and repeat").assertExists()
    }
}
