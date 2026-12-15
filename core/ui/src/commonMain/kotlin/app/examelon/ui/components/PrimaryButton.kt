package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** The one primary action on a screen: `brand` fill, 48dp tall, `radius-md`. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val c = Examelon.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused = source.keyboardFocused()
    val fill = when {
        !enabled -> c.surfaceSunken
        pressed -> c.brandStrong
        else -> c.brand
    }
    val content = if (enabled) c.onBrand else c.inkSubtle
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SizeTap)
            .focusRing(focused, c.focusRing, Radius.md)
            .tactile(c.brandStrong, pressed && enabled && !loading, enabled, RoundedCornerShape(Radius.md))
            .background(fill, RoundedCornerShape(Radius.md))
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { if (loading) contentDescription = "$text, in progress" },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = content, strokeWidth = 2.5.dp)
        } else {
            Text(text, style = Examelon.type.bodyStrong, color = content)
        }
    }
}

@Preview
@Composable
private fun PrimaryButtonPreview() = ThemesSideBySide {
        PrimaryButton("Start practice", {})
        PrimaryButton("Choose an answer to continue", {}, enabled = false)
        PrimaryButton("Signing in", {}, loading = true)
}
