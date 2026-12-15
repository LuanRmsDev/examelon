
package app.examelon.screens

import app.examelon.ui.components.LocalFillCellHeight
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True when the window is wide enough for the sidebar layout: content in card grids instead of one column. */
val LocalWideLayout = staticCompositionLocalOf { false }

/**
 * The width a screen's content really has: the window minus the sidebar, the page's maximum width and its side padding. A foldable or a
 * small tablet is wide enough for the sidebar yet leaves a narrow column, so layouts that split the page or count columns ask this, not
 * [LocalWideLayout]. Large before a screen has been measured.
 */
val LocalContentWidth = staticCompositionLocalOf { 1040.dp }

/** Room needed to put two columns side by side (a main column of about 500dp and a side column). Below it the page is one column. */
val SplitContentWidth = 760.dp

/** True when the page has room for two columns next to each other. */
@Composable
fun hasRoomForTwoColumns(): Boolean = LocalContentWidth.current >= SplitContentWidth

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
    val side = if (wide) Space.s8 else Space.s4
    val maxPage = if (wide) 1040.dp else 560.dp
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

/**
 * [items] in as many equal columns as fit: each is at least [minCell] wide, up to [maxColumns]. It measures the room it is given (a card
 * on a foldable is much narrower than the window), so a name never gets squeezed into a sliver.
 */
@Composable
fun <T> Grid(items: List<T>, modifier: Modifier = Modifier, minCell: Dp = 260.dp, maxColumns: Int = 3, item: @Composable (T) -> Unit) {
    val gap = Space.s4
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = gridColumns(maxWidth, minCell, gap, maxColumns)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            items.chunked(columns).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    // Cards in one row share the tallest one's height.
                    CompositionLocalProvider(LocalFillCellHeight provides true) {
                        rowItems.forEach { Box(Modifier.weight(1f).fillMaxHeight()) { item(it) } }
                    }
                    repeat(columns - rowItems.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** How many columns of at least [minCell] (with [gap] between them) fit in [width]: at least 1, at most [maxColumns]. */
fun gridColumns(width: Dp, minCell: Dp, gap: Dp, maxColumns: Int): Int = ((width + gap) / (minCell + gap)).toInt().coerceIn(1, maxColumns)
