package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** Web and tablet navigation: 240dp on `surface`, the logo, then the same four tabs. Active item is `brand-soft` with `on-brand-soft` text. */
@Composable
fun AppSidebar(selected: Tab, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Row(modifier.width(241.dp).fillMaxHeight()) {
        Column(
            Modifier.width(240.dp).fillMaxHeight().background(c.surface).verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                .padding(Space.s4), verticalArrangement = Arrangement.spacedBy(Space.s6),
        ) {
            ExamelonLogo(height = 28.dp, Modifier.padding(start = Space.s2, top = Space.s2))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                Tab.entries.forEach { tab ->
                    val on = tab == selected
                    val source = remember { MutableInteractionSource() }
                    val focused = source.keyboardFocused()
                    val shape = RoundedCornerShape(Radius.md)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .focusRing(focused, c.focusRing, Radius.md)
                            .background(if (on) c.brandSoft else Color.Transparent, shape)
                            .selectable(selected = on, interactionSource = source, indication = null, role = Role.Tab) { onSelect(tab) }
                            .padding(horizontal = Space.s3),
                        horizontalArrangement = Arrangement.spacedBy(Space.s3),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tint = if (on) c.onBrandSoft else c.inkMuted
                        ExIconView(tab.icon, tint)
                        Text(tab.label, style = Examelon.type.bodyStrong, color = tint)
                    }
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
    }
}

@Preview
@Composable
private fun AppSidebarPreview() = ThemesSideBySide {
    Box(Modifier.height(360.dp)) { AppSidebar(Tab.Practice, {}) }
}
