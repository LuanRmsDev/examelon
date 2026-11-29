package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.ExamelonTheme
import app.examelon.ui.theme.Space

/** Shows [content] in the light and dark themes side by side, on `canvas`, the way the component sheets do. */
@Composable
internal fun ThemesSideBySide(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        listOf(false, true).forEach { dark ->
            ExamelonTheme(darkTheme = dark) {
                Column(
                    Modifier.width(360.dp).background(Examelon.colors.canvas).padding(Space.s4),
                    verticalArrangement = Arrangement.spacedBy(Space.s3),
                ) { content() }
            }
        }
    }
}
