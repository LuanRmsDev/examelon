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

/**
 * One question page for every exercise and test. [left] holds what to know or look at (time, task, instructions, and any
 * passage or picture); [right] holds what to do (the options and the button, in a card).
 *
 * The page layout standard (`Layout.kt`) applied to a question page. Pass [PageWidth.Wide] as `maxWidth` of [FeatureScaffold]:
 * 1. **Two columns only for material.** With at least [TwoColumnsFrom] of room, the page splits only when [material] is true:
 *    the left side has something to read or look at while answering (a passage, a picture, a prompt to keep in view).
 * 2. **Otherwise one column**, at most [PageWidth.Reading] wide and centered: the context first, the answer card under it. A clock,
 *    a progress bar and a line of instructions are not material, and a sentence to complete belongs in the answer card.
 * 3. **Phones and narrow windows always stack**, in the same order (context, then answer card).
 * 4. With no [left], the answer card is that one column on its own.
 *
 * The page header keeps the wide width on every question, so the title does not move when one question has material and the next has not.
 */
@Composable
fun SplitPage(
    modifier: Modifier = Modifier,
    left: (@Composable ColumnScope.() -> Unit)? = null,
    material: Boolean = left != null,
    right: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = this.maxWidth >= TwoColumnsFrom
        when {
            wide && left != null && material -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s8)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.Start, content = left)
                ExCard(Modifier.weight(1f), spacing = Space.s4) { Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = right) }
            }
            wide -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = PageWidth.Reading).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
                    left?.invoke(this)
                    ExCard(Modifier.fillMaxWidth(), spacing = Space.s4) { Column(verticalArrangement = Arrangement.spacedBy(Space.s4), content = right) }
                }
            }
            else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4), horizontalAlignment = Alignment.Start) {
                left?.invoke(this)
                right()
            }
        }
    }
}
