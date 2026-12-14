
package app.examelon.screens

import app.examelon.ui.components.AppSidebar
import app.examelon.ui.components.BottomNavigation
import app.examelon.ui.components.Tab
import app.examelon.ui.theme.Examelon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Below this width the app uses the bottom bar; at or above it, the sidebar. */
private val SidebarBreakpoint = 840.dp

/** Home, Exams, Practice and Profile with the right navigation for the window: a bottom bar, or a left sidebar. */
@Composable
fun AppShell(selected: Tab, onSelect: (Tab) -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Examelon.colors.canvas)) {
        val wide = maxWidth >= SidebarBreakpoint
        CompositionLocalProvider(LocalWideLayout provides wide) {
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    AppSidebar(selected, onSelect)
                    Box(Modifier.weight(1f)) { content() }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) { content() }
                    BottomNavigation(selected, onSelect, Modifier.navigationBarsPadding())
                }
            }
        }
    }
}
