
package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController

/** On the web, ties the back stack to the browser's address bar and Back button, so refresh and Back work. Nothing on Android and iOS. */
@Composable
expect fun BindBrowserHistory(navController: NavHostController)

/**
 * On the web, clears the screen name from the address bar (`#/profile` becomes the bare address). After sign-in the app opens the
 * screen the address names, so without this the next person to sign in, or the same one with a new account, would land on the
 * screen the last session ended on. Nothing on Android and iOS.
 */
expect fun resetBrowserAddress()
