package app.examelon.ui.components

import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** From this width a question page is shown in two columns. */
val SplitFrom = 720.dp

/** How wide a two-column page grows on a big screen. Pass it as `maxWidth` of [FeatureScaffold] for such a page. */
val WidePageWidth = 1040.dp

/**
 * One question page for every exercise and test: what to read, see or know on the left ([left]: time, description, passage,
 * picture), what to do on the right ([right]: the options and the button, in a card). On a phone, or a narrow window, they
 * stack in the same order. With no [left] on a wide window the answer is one centered card instead of a thin column.
 */
@Composable
fun SplitPage(
    modifier: Modifier = Modifier,
    left: (@Composable ColumnScope.() -> Unit)? = null,
    right: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = this.maxWidth >= SplitFrom
        when {
            wide && left != null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.Start, content = left)
                ExCard(Modifier.weight(1f), spacing = Space.s4) { Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = right) }
            }
            wide -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                ExCard(Modifier.widthIn(max = 640.dp), spacing = Space.s4) { Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = right) }
            }
            else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.Start) {
                left?.invoke(this)
                right()
            }
        }
    }
}
