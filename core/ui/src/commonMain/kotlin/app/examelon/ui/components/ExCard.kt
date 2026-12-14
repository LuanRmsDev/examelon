package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** `ex-card`: `surface` with a `border` hairline, `radius-lg` and `shadow-sm`. Padding is `space-4` unless told otherwise. */
@Composable
fun ExCard(
    modifier: Modifier = Modifier,
    padding: Dp = Space.s4,
    spacing: Dp = Space.s4,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.lg)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, ambientColor = c.shadowKey.copy(alpha = 0.08f), spotColor = c.shadowKey.copy(alpha = 0.08f))
            .background(c.surface, shape)
            .border(1.dp, c.border, shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(spacing),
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
