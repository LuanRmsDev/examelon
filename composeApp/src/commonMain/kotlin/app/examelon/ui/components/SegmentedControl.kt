package app.examelon.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.mutableStateOf

/** Two-option switch in a `surface-sunken` well; the selected option lifts onto `surface`. */
@Composable
fun SegmentedControl(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Examelon.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.surfaceSunken, RoundedCornerShape(Radius.md))
            .padding(Space.s1)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.s1),
    ) {
        options.forEachIndexed { i, option ->
            val selected = i == selectedIndex
            val source = remember { MutableInteractionSource() }
            val focused = source.keyboardFocused()
            val fill by animateColorAsState(if (selected) c.surface else Color.Transparent, tween(150))
            val shape = RoundedCornerShape(Radius.md - Space.s1 + 2.dp)
            Box(
                Modifier
                    .weight(1f)
                    .height(SizeTap)
                    .focusRing(focused, c.focusRing, 10.dp)
                    .then(if (selected) Modifier.shadow(1.dp, shape, ambientColor = c.shadowKey.copy(alpha = 0.08f), spotColor = c.shadowKey.copy(alpha = 0.08f)) else Modifier)
                    .background(fill, shape)
                    .then(if (selected) Modifier.border(1.dp, c.border, shape) else Modifier)
                    .selectable(selected = selected, enabled = enabled, role = Role.Tab, interactionSource = source, indication = null) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(option, style = Examelon.type.bodyStrong, color = if (selected) c.ink else c.inkMuted)
            }
        }
    }
}

@Preview
@Composable
private fun SegmentedControlPreview() = ThemesSideBySide {
        var i by remember { mutableStateOf(0) }
        SegmentedControl(listOf("Light", "Dark"), i, { i = it })
}
