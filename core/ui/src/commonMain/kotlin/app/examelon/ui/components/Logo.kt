package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Paths copied from design-system/assets/Logos/examelon-logo.svg.
// Mark viewBox: 4 24 108 92. Full logo viewBox: 4 24 464 92. The wordmark is custom lettering: never retype it in a font.
private const val BODY =
    "M18 76 C18 51 37 34 60 34 C69 34 75 33 79.5 30.5 Q83 28.8 85.5 31.5 C94 41 102 51 107 61 Q108.5 64 106 66 C99.5 72 92 76 82 76 Z"
private const val TAIL =
    "M20 72 C14 78 12 85 12 92 A16 16 0 0 0 28 108 A14 14 0 0 0 42 94 A11 11 0 0 0 31 83 A8 8 0 0 0 23 91 A5.5 5.5 0 0 0 28.5 96.5"
private const val SMILE = "M104 65.5 C99.5 68.5 95 69.5 90.5 69"
private val WORDMARK = listOf(
    "M4.5 40 H35.5 A15.5 15.5 0 1 0 31.9 50",
    "M50.5 24.5 L75.5 55.5 M75.5 24.5 L50.5 55.5",
    "M121.5 24.5 V55.5",
    "M136.5 55.5 V36 A12.5 12.5 0 0 1 161.5 36 V55.5 M161.5 36 A12.5 12.5 0 0 1 186.5 36 V55.5",
    "M201.5 40 H232.5 A15.5 15.5 0 1 0 228.9 50",
    "M247.5 12.5 V55.5",
    "M308.5 55.5 V36 A12.5 12.5 0 0 1 333.5 36 V55.5",
)

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

private fun DrawScope.mark(color: Color) {
    drawPath(path(BODY), color)
    drawRoundRect(color, Offset(36f, 68f), Size(10f, 20f), CornerRadius(5f))
    drawRoundRect(color, Offset(66f, 68f), Size(10f, 20f), CornerRadius(5f))
    drawPath(path(TAIL), color, style = Stroke(8.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path(SMILE), Color.White, style = Stroke(2.4f, cap = StrokeCap.Round))
    drawCircle(Color.White, 8.5f, Offset(87f, 53f))
    drawCircle(Color(0xFF14231C), 3.8f, Offset(89.6f, 52f))
}

/** The chameleon mark alone. Use where the name is already visible. Minimum height 20dp. */
@Composable
fun ExamelonMark(modifier: Modifier = Modifier, color: Color = Examelon.colors.brand) {
    Canvas(modifier.aspectRatio(108f / 92f).semantics { contentDescription = "Examelon" }) {
        val s = size.width / 108f
        withTransform({ scale(s, s, Offset.Zero); translate(-4f, -24f) }) { mark(color) }
    }
}

/** The horizontal logo: mark plus wordmark. Minimum width 96dp; keep a quarter of the mark's height clear on every side. */
@Composable
fun ExamelonLogo(height: Dp, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    val wordmark = remember { WORDMARK.map(::path) }
    val circles = remember { listOf(Offset(106f, 40f), Offset(278f, 40f)) }
    Canvas(modifier.height(height).aspectRatio(464f / 92f).semantics { contentDescription = "Examelon" }) {
        val s = size.width / 464f
        withTransform({ scale(s, s, Offset.Zero); translate(-4f, -24f) }) {
            mark(c.brand)
            withTransform({ translate(126f, 28f) }) {
                val stroke = Stroke(9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                wordmark.forEach { drawPath(it, c.ink, style = stroke) }
                circles.forEach { drawCircle(c.ink, 15.5f, it, style = stroke) }
            }
        }
    }
}

@Preview
@Composable
private fun LogoPreview() = ThemesSideBySide {
    ExamelonLogo(height = 36.dp)
    ExamelonMark(Modifier.height(48.dp))
}
