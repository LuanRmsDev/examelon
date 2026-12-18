package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/**
 * The page frame of a full-screen feature, so every one lines up the same way: a back control (with an optional
 * [headerTrailing] on the right, such as "Clip 3 of 20"), then the [title] block, then [content], all in one column
 * centered up to [maxWidth], scrolling, with `space-6` between sections.
 *
 * Change the frame here, not in the screens. A screen that needs more room (a side panel) passes a larger [maxWidth];
 * the header and the content still share the same edges.
 *
 * [titleExtras] go under the subtitle (exam tags, skill chips). A null [title] leaves the title block out and a null
 * [onBack] leaves the back row out (a timed exam). [pinnedHeader] stays at the top while the content scrolls (the exam clock).
 * When [scrollKey] changes the page starts again at the top (the next question of a test).
 */
@Composable
fun FeatureScaffold(
    title: String?,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    backEnabled: Boolean = true,
    maxWidth: Dp = PageWidth.Reading,
    headerTrailing: @Composable () -> Unit = {},
    titleExtras: @Composable ColumnScope.() -> Unit = {},
    pinnedHeader: (@Composable () -> Unit)? = null,
    scrollKey: Any? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Examelon.colors
    Box(modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxWidth).fillMaxSize()) {
            pinnedHeader?.invoke()
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberSaveable(scrollKey, saver = ScrollState.Saver) { ScrollState(0) }).padding(horizontal = Space.s4, vertical = Space.s4),
                verticalArrangement = Arrangement.spacedBy(Space.s6),
            ) {
                if (onBack != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        BackAction(onBack, enabled = backEnabled)
                        headerTrailing()
                    }
                }
                if (title != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                        Text(title, style = Examelon.type.heading1, color = c.ink)
                        if (subtitle != null) Text(subtitle, style = Examelon.type.body, color = c.inkMuted)
                        titleExtras()
                    }
                }
                content()
            }
        }
    }
}

/**
 * The back control of a full-screen state (loading, error) in the exact spot [FeatureScaffold] puts it, so it does not
 * jump when the real screen replaces the spinner. Use inside a full-size `Box` with `safeDrawingPadding`.
 */
@Composable
fun BoxScope.FeatureBackAction(onBack: () -> Unit) {
    Box(Modifier.align(Alignment.TopCenter).widthIn(max = PageWidth.Reading).fillMaxWidth().padding(Space.s4)) {
        BackAction(onBack)
    }
}
