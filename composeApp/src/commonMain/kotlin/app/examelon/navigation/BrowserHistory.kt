package app.examelon.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController

/** On the web, ties the back stack to the browser's address bar and Back button, so refresh and Back work. Nothing on Android and iOS. */
@Composable
expect fun BindBrowserHistory(navController: NavHostController)
