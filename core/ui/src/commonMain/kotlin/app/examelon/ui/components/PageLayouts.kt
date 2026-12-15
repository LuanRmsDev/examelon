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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The widest a full-screen feature grows on a big screen when it uses two columns; a phone keeps [FeatureColumnWidth]. */
val WidePageWidth = 1040.dp

/** Room needed to put two columns side by side. Below it the page is one column. */
val TwoColumnsFrom = 720.dp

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
 * A question page: what to read, look at or hear ([context]) beside what to do about it ([answer]). With room (a wide window) they are two
 * columns, the answer in a card; with no [context] the answer is one centered card instead of a thin column in a wide page; on a phone
 * they stack. The screen's frame must allow the width (`maxWidth = WidePageWidth`).
 */
@Composable
fun ContextAnswer(
    context: (@Composable ColumnScope.() -> Unit)?,
    modifier: Modifier = Modifier,
    answer: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth >= TwoColumnsFrom
        when {
            wide && context != null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.CenterHorizontally, content = context)
                ExCard(Modifier.weight(1f), spacing = Space.s4) { Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = answer) }
            }
            wide -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                ExCard(Modifier.widthIn(max = 640.dp), spacing = Space.s4) { Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = answer) }
            }
            else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.CenterHorizontally) {
                context?.invoke(this)
                answer()
            }
        }
    }
}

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
        if (maxWidth >= TwoColumnsFrom) {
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
