package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** `ex-track`: an 8dp pill bar in `surface-sunken`, filled with [color]. Exposes its value to screen readers. */
@Composable
fun ProgressTrack(fraction: Float, color: Color, label: String, have: Int, need: Int, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(c.surfaceSunken, CircleShape)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(have.toFloat(), 0f..need.toFloat(), need - 1)
            },
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).background(color, CircleShape))
    }
}

@Preview
@Composable
private fun ProgressTrackPreview() = ThemesSideBySide {
        ProgressTrack(0.66f, Examelon.colors.skillSpeaking, "Speaking evidence", 4, 6)
}
