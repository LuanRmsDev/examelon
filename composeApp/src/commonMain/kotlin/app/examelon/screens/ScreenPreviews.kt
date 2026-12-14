
package app.examelon.screens

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.ExamelonTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A phone-sized screen in light and dark side by side, for previews. */
@Composable
internal fun PhoneScreens(content: @Composable () -> Unit) {
    Row {
        listOf(false, true).forEach { dark ->
            ExamelonTheme(darkTheme = dark) {
                Box(Modifier.width(390.dp).height(844.dp).background(Examelon.colors.canvas)) { content() }
            }
        }
    }
}

/** A desktop-sized screen in the wide layout (no sidebar), for previews. */
@Composable
internal fun WideScreen(dark: Boolean = false, content: @Composable () -> Unit) {
    ExamelonTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalWideLayout provides true) {
            Box(Modifier.width(1100.dp).height(760.dp).background(Examelon.colors.canvas)) { content() }
        }
    }
}
