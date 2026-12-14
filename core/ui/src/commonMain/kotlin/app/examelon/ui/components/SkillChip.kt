package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** `SkillChip`: pill naming one skill. Unselected is the soft tint; selected is the solid skill color. Icon and name always together. */
@Composable
fun SkillChip(skill: SkillKind, modifier: Modifier = Modifier, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = Examelon.colors
    val fill by animateColorAsState(if (selected) skill.color(c) else skill.soft(c), tween(150))
    val content = if (selected) c.onSkill else skill.color(c)
    val source = remember { MutableInteractionSource() }
    val focused = source.keyboardFocused()
    Row(
        modifier
            .heightIn(min = 36.dp)
            .focusRing(focused && onClick != null, c.focusRing, 18.dp)
            .background(fill, CircleShape)
            .then(
                if (onClick != null) Modifier.selectable(selected = selected, interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
                else Modifier,
            )
            .padding(start = 10.dp, end = Space.s3),
        horizontalArrangement = Arrangement.spacedBy(Space.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExIconView(skill.icon, content, size = 16.dp)
        Text(skill.label, style = Examelon.type.label, color = content)
    }
}

@Preview
@Composable
private fun SkillChipPreview() = ThemesSideBySide {
        SkillKind.entries.forEachIndexed { i, s -> SkillChip(s, selected = i % 2 == 1, onClick = {}) }
}
