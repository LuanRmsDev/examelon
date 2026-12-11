package app.examelon.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space

/** How the platform draws its back control: Android an arrow, iOS a chevron with the word, the web the word alone. */
enum class BackStyle { ARROW, CHEVRON_AND_TEXT, TEXT }

/** The style of the platform the app runs on. */
internal expect val platformBackStyle: BackStyle

/** The back control of each platform, with a 48dp touch target. */
@Composable
fun BackAction(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val tint = if (enabled) Examelon.colors.brand else Examelon.colors.inkSubtle
    val style = platformBackStyle
    Row(
        modifier
            .defaultMinSize(minWidth = SizeTap, minHeight = SizeTap)
            .semantics { contentDescription = "Back" }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s3),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (style) {
            BackStyle.ARROW -> ExIconView(ExIcons.ArrowBack, tint)
            BackStyle.CHEVRON_AND_TEXT -> {
                ExIconView(ExIcons.ChevronLeft, tint)
                Text("Back", style = Examelon.type.label, color = tint)
            }
            BackStyle.TEXT -> Text("Back", style = Examelon.type.label, color = tint)
        }
    }
}
