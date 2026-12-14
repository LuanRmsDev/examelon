package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview

/** Compact text action in brand color: "Show", "Hide". Keeps a 48dp touch target. */
@Composable
fun QuietAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = SizeTap, minHeight = SizeTap)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s3),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Examelon.type.label, color = if (enabled) Examelon.colors.brand else Examelon.colors.inkSubtle)
    }
}

@Preview
@Composable
private fun QuietActionPreview() = ThemesSideBySide {
        QuietAction("Skip for now", {})
        QuietAction("Cancel", {}, enabled = false)
}
