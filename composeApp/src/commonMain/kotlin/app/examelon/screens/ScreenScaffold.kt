
package app.examelon.screens

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/** True when the window is wide enough for the sidebar layout: content in card grids instead of one column. */
val LocalWideLayout = staticCompositionLocalOf { false }

/** Page frame shared by the tab screens: scrolls, centers up to 1040dp on wide windows (560dp on a tablet), `space-6` between sections. */
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleStyle: TextStyle = Examelon.type.displayL,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Examelon.colors
    val wide = LocalWideLayout.current
    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = if (wide) 1040.dp else 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) Space.s8 else Space.s4, vertical = if (wide) Space.s8 else Space.s6),
            verticalArrangement = Arrangement.spacedBy(Space.s6),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                Text(title, style = titleStyle, color = c.ink)
                if (subtitle != null) Text(subtitle, style = Examelon.type.body, color = c.inkMuted)
            }
            content()
        }
    }
}

/** [items] laid out in [columns] equal columns on a wide window and in one column otherwise. */
@Composable
fun <T> Grid(items: List<T>, modifier: Modifier = Modifier, columns: Int = if (LocalWideLayout.current) 3 else 1, item: @Composable (T) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
        items.chunked(columns).forEach { rowItems ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s4)) {
                rowItems.forEach { Box(Modifier.weight(1f)) { item(it) } }
                repeat(columns - rowItems.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}
