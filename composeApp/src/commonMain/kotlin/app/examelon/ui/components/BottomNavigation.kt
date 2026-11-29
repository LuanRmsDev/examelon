package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.ui.tooling.preview.Preview

enum class Tab(val label: String, val icon: ExIcon) {
    Home("Home", ExIcons.Home),
    Tests("Tests", ExIcons.ExamTimer),
    Practice("Practice", ExIcons.Practice),
    Profile("Profile", ExIcons.Profile),
}

/**
 * Mobile tab bar: `surface` with a hairline top border. The active tab's icon sits on a `brand-soft` pill and icon and
 * label turn `brand`; inactive tabs use `ink-muted`. Hide it in exam mode. Add the system inset padding at the call site.
 */
@Composable
fun BottomNavigation(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Column(modifier.fillMaxWidth().background(c.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.s2, vertical = Space.s2).selectableGroup()) {
            Tab.entries.forEach { tab ->
                val active = tab == selected
                val source = remember { MutableInteractionSource() }
                val focused = source.keyboardFocused()
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .focusRing(focused, c.focusRing, Radius.md)
                        .selectable(selected = active, interactionSource = source, indication = null, role = Role.Tab) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    val tint = if (active) c.brand else c.inkMuted
                    Box(
                        Modifier.height(32.dp).width(56.dp).background(if (active) c.brandSoft else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { ExIconView(tab.icon, tint) }
                    Text(tab.label, style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = tint)
                }
            }
        }
    }
}

@Preview
@Composable
private fun BottomNavigationPreview() = ThemesSideBySide {
        Tab.entries.forEach { BottomNavigation(it, {}) }
}
