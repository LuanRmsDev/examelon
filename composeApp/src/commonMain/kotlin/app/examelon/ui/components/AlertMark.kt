package app.examelon.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.error
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space

/** An error or status mark that does not rely on color alone: outlined circle with a bar and a dot. */
@Composable
fun AlertMark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(16.dp)) {
        val w = 1.75.dp.toPx()
        drawCircle(color, radius = size.minDimension / 2 - w / 2, style = Stroke(w))
        drawLine(color, Offset(size.width / 2, size.height * 0.30f), Offset(size.width / 2, size.height * 0.56f), w, StrokeCap.Round)
        drawCircle(color, radius = w * 0.65f, center = Offset(size.width / 2, size.height * 0.74f))
    }
}

@Preview
@Composable
private fun AlertMarkPreview() = ThemesSideBySide {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) { AlertMark(Examelon.colors.danger); AlertMark(Examelon.colors.warning) }
}
