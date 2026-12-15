package app.examelon.ui.components

import app.examelon.shared.api.WordResult
import app.examelon.shared.api.WordStatus
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A filter toggle. Selected is `brand-soft` with a `brand` outline and a check, so color is never the only signal. */
@Composable
fun FilterChip(text: String, selected: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.md)
    Box(
        modifier
            .defaultMinSize(minHeight = SizeTap)
            .background(if (selected) c.brandSoft else c.surface, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.brand else c.borderStrong, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = Space.s3, vertical = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (selected) "\u2713 $text" else text,
            style = Examelon.type.label,
            color = if (!enabled) c.inkSubtle else if (selected) c.onBrandSoft else c.ink,
        )
    }
}

/** A problem to fix, with the same icon and word treatment as field errors, so it does not rely on color. */
@Composable
fun Message(text: String, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Row(
        modifier.fillMaxWidth().background(c.dangerSoft, RoundedCornerShape(Radius.md)).padding(Space.s4).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        AlertMark(c.danger, Modifier.padding(top = 3.dp))
        Text(text, style = Examelon.type.body, color = c.ink)
    }
}

/** The original sentence, word by word. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordChips(words: List<WordResult>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        words.forEach { w ->
            val feedback = when (w.status) {
                WordStatus.CORRECT -> WordFeedback.Correct
                WordStatus.CLOSE -> WordFeedback.Close
                WordStatus.WRONG -> WordFeedback.Wrong
                WordStatus.MISSED -> WordFeedback.Missed
            }
            WordChip(w.word, feedback, heard = w.heard)
        }
    }
}

/** m:ss, as the design system writes exercise times. */
fun formatTime(ms: Int): String = "${ms / 60_000}:" + (ms / 1000 % 60).toString().padStart(2, '0')
