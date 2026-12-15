package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Set by grids so the cards in one row stretch to the same height. */
val LocalFillCellHeight = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * `ex-card`: `surface`, `radius-lg`, padding `space-4` unless told otherwise. Given [onClick] it is a button in the Lingo style: a 2dp
 * `border` outline and a 4dp solid bottom edge that the card sinks onto while pressed. Without it, a hairline `border` and `shadow-sm`.
 */
@Composable
fun ExCard(
    modifier: Modifier = Modifier,
    padding: Dp = Space.s4,
    spacing: Dp = Space.s4,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.lg)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val frame = if (onClick != null) {
        Modifier.tactile(c.border, pressed, true, shape).background(c.surface, shape).border(2.dp, c.border, shape)
            .focusRing(source.keyboardFocused(), c.focusRing, Radius.lg)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
    } else {
        Modifier.shadow(1.dp, shape, ambientColor = c.shadowKey.copy(alpha = 0.08f), spotColor = c.shadowKey.copy(alpha = 0.08f))
            .background(c.surface, shape).border(1.dp, c.border, shape)
    }
    Column(
        modifier.fillMaxWidth().then(if (LocalFillCellHeight.current) Modifier.fillMaxHeight() else Modifier).then(frame).padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically),
        content = content,
    )
}

/** Small brand-colored label above a card title: "Placement test", "Recommended". */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = Examelon.type.label, color = Examelon.colors.brand)

@Preview
@Composable
private fun ExCardPreview() = ThemesSideBySide {
    ExCard {
        Eyebrow("Recommended")
        Text("Speaking is your lowest skill", style = Examelon.type.heading2, color = Examelon.colors.ink)
        ExButton("Practice speaking", {})
    }
}
