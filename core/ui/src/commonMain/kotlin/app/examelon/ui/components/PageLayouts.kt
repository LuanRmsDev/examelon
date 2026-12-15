package app.examelon.ui.components

import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * [items] in as many equal columns as fit: each is at least [minCell] wide, up to [maxColumns]. It measures the room it is given (a card
 * on a foldable is much narrower than the window), so a name never gets squeezed into a sliver. Cards in one row share the tallest one's height.
 */
@Composable
fun <T> Grid(items: List<T>, modifier: Modifier = Modifier, minCell: Dp = 260.dp, maxColumns: Int = 3, item: @Composable (T) -> Unit) {
    val gap = Space.s4
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = gridColumns(maxWidth, minCell, gap, maxColumns)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            items.chunked(columns).forEach { rowItems ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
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

/**
 * A [side] panel (the recording, the picture, the prompt) beside the [main] column (the questions) with room; stacked on a phone.
 * The main column is a little wider, since it holds the work.
 */
@Composable
fun SidePanelPage(
    side: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    main: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth >= SplitFrom) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s4), content = side)
                Column(Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(Space.s6), content = main)
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s6)) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = side)
                main()
            }
        }
    }
}
