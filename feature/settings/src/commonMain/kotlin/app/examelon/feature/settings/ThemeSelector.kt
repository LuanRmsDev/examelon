package app.examelon.feature.settings

import app.examelon.domain.settings.ThemeMode
import app.examelon.ui.components.ExIconView
import app.examelon.ui.components.ExIcons
import app.examelon.ui.components.ThemesSideBySide
import app.examelon.ui.components.focusRing
import app.examelon.ui.components.keyboardFocused
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

private fun ThemeMode.icon() = when (this) { ThemeMode.System -> ExIcons.Monitor; ThemeMode.Light -> ExIcons.Sun; ThemeMode.Dark -> ExIcons.Moon }

/** Appearance: System, Light and Dark, each with an icon, in a `surface-sunken` well. */
@Composable
fun ThemeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        Row(
            Modifier.fillMaxWidth().background(c.surfaceSunken, RoundedCornerShape(Radius.md)).padding(Space.s1).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.s1),
        ) {
            ThemeMode.entries.forEach { mode ->
                val on = mode == selected
                val source = remember { MutableInteractionSource() }
                val focused = source.keyboardFocused()
                val shape = RoundedCornerShape(10.dp)
                val fill by animateColorAsState(if (on) c.surface else androidx.compose.ui.graphics.Color.Transparent, tween(150))
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 64.dp)
                        .focusRing(focused, c.focusRing, 10.dp)
                        .background(fill, shape)
                        .then(if (on) Modifier.border(1.dp, c.border, shape) else Modifier)
                        .selectable(selected = on, interactionSource = source, indication = null, role = Role.RadioButton) { onSelect(mode) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    ExIconView(mode.icon(), if (on) c.brand else c.inkMuted)
                    Text(mode.label, style = Examelon.type.bodyStrong, color = if (on) c.ink else c.inkMuted)
                }
            }
        }
        Text("System follows your device setting.", style = Examelon.type.caption, color = c.inkMuted)
    }
}

@Preview
@Composable
private fun ThemeSelectorPreview() = ThemesSideBySide {
    ThemeSelector(ThemeMode.System, {})
    ThemeSelector(ThemeMode.Dark, {})
}
