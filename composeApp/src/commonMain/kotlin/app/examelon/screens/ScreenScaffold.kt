
package app.examelon.screens

import app.examelon.ui.components.PageWidth
import app.examelon.ui.components.TwoColumnsFrom
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle

/** True when the window is wide enough for the sidebar layout: content in card grids instead of one column. */
val LocalWideLayout = staticCompositionLocalOf { false }

/**
 * The width a screen's content really has: the window minus the sidebar, the page's maximum width and its side padding. A foldable or a
 * small tablet is wide enough for the sidebar yet leaves a narrow column, so layouts that split the page or count columns ask this, not
 * [LocalWideLayout]. Large before a screen has been measured.
 */
val LocalContentWidth = staticCompositionLocalOf { PageWidth.Wide }

/** True when the page has room for two columns next to each other ([TwoColumnsFrom], the layout standard in `Layout.kt`). */
@Composable
fun hasRoomForTwoColumns(): Boolean = LocalContentWidth.current >= TwoColumnsFrom

/** Page frame shared by the tab screens: scrolls, centers up to [PageWidth.Wide] with the sidebar ([PageWidth.Reading] with the bottom bar), `space-6` between sections. */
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
    val side = if (wide) Space.s8 else Space.s4
    val maxPage = if (wide) PageWidth.Wide else PageWidth.Reading
    BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars), contentAlignment = Alignment.TopCenter) {
        val contentWidth = minOf(maxWidth, maxPage) - side * 2
        CompositionLocalProvider(LocalContentWidth provides contentWidth) {
            Column(
                Modifier
                    .widthIn(max = maxPage)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = side, vertical = if (wide) Space.s8 else Space.s6),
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
}

