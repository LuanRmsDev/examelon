package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** An icon on the 24 grid with a 2 stroke, drawn from the same geometry as design-system/assets/Icons. */
class ExIcon(private val paths: List<String> = emptyList(), private val circles: List<Triple<Float, Float, Float>> = emptyList(), private val rects: List<FloatArray> = emptyList()) {
    fun parsed(): List<Path> = paths.map { PathParser().parsePathString(it).toPath() }
    val circleList get() = circles
    val rectList get() = rects
}

object ExIcons {
    val Listening = ExIcon(listOf("M4 15v-3a8 8 0 0 1 16 0v3", "M4 15.5A2.5 2.5 0 0 1 6.5 13H8v7H6.5A2.5 2.5 0 0 1 4 17.5z", "M20 15.5a2.5 2.5 0 0 0-2.5-2.5H16v7h1.5a2.5 2.5 0 0 0 2.5-2.5z"))
    val Speaking = ExIcon(listOf("M5.5 11a6.5 6.5 0 0 0 13 0", "M12 17.5V21"), rects = listOf(floatArrayOf(9f, 3f, 6f, 11f, 3f)))
    val Reading = ExIcon(listOf("M12 7c-2.5-1.6-5.5-2-9-1.5v13c3.5-.5 6.5 0 9 1.5 2.5-1.5 5.5-2 9-1.5v-13C17.5 5 14.5 5.4 12 7z", "M12 7v13"))
    val Writing = ExIcon(listOf("M16 4.5l3.5 3.5L9 18.5 4.5 19.5 5.5 15z", "M13.5 7l3.5 3.5"))
    val Grammar = ExIcon(listOf("M3 19L7.5 5 12 19", "M4.6 14h5.8", "M21 12v7"), circles = listOf(Triple(17.5f, 15.5f, 3.5f)))
    val Vocabulary = ExIcon(listOf("M7.5 4h10A2.5 2.5 0 0 1 20 6.5v10", "M6.5 12.5h6", "M6.5 16.5h3.5"), rects = listOf(floatArrayOf(3f, 8f, 13f, 13f, 2f)))
    val ExamTimer = ExIcon(listOf("M12 9.5v4l2.5 2", "M9.5 2.5h5", "M18.5 6l1.5-1.5"), circles = listOf(Triple(12f, 13.5f, 7.5f)))
    val LevelUp = ExIcon(listOf("M4 19h16", "M6 15l4-4 3 3 5-6", "M14 8h4v4"))

    // General interface icons, Lucide-style at 2px stroke (design-system README: Iconography).
    val Home = ExIcon(listOf("M4 11 L12 4 L20 11 V20 H14.5 V14.5 H9.5 V20 H4 Z"))
    /** A graduation cap: studying, not working out. */
    val Practice = ExIcon(listOf("M2 9.5 12 5l10 4.5-10 4.5z", "M6 11.3V16c0 1.6 2.7 3 6 3s6-1.4 6-3v-4.7", "M22 9.5V15"))
    val Profile = ExIcon(listOf("M4 20c1.5-3.5 4.5-5 8-5s6.5 1.5 8 5"), circles = listOf(Triple(12f, 8f, 4f)))
    val Chevron = ExIcon(listOf("M9 6l6 6-6 6"))
    val ChevronLeft = ExIcon(listOf("M15 6l-6 6 6 6"))
    val ArrowBack = ExIcon(listOf("M19 12H5", "M12 19l-7-7 7-7"))
    val Monitor = ExIcon(listOf("M12 16v4", "M8 20h8"), rects = listOf(floatArrayOf(3f, 4f, 18f, 12f, 2f)))
    val Sun = ExIcon(listOf("M12 2.5v2M12 19.5v2M4.6 4.6l1.4 1.4M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4.6 19.4L6 18M18 6l1.4-1.4"), circles = listOf(Triple(12f, 12f, 4f)))
    val Moon = ExIcon(listOf("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"))
    val Check = ExIcon(listOf("M5 12.5l4.5 4.5L19 7.5"))
    val Close = ExIcon(listOf("M6 6l12 12", "M18 6L6 18"))
}

@Composable
fun ExIconView(icon: ExIcon, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, strokeWidth: Float = 2f) {
    val paths = remember(icon) { icon.parsed() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) {
            val stroke = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { drawPath(it, tint, style = stroke) }
            icon.circleList.forEach { (x, y, r) -> drawCircle(tint, r, Offset(x, y), style = stroke) }
            icon.rectList.forEach { (x, y, w, h, r) -> drawRoundRect(tint, Offset(x, y), Size(w, h), CornerRadius(r), style = stroke) }
        }
    }
}

@Preview
@Composable
private fun IconsPreview() = ThemesSideBySide {
    val all = listOf(
        ExIcons.Listening, ExIcons.Speaking, ExIcons.Reading, ExIcons.Writing, ExIcons.Grammar, ExIcons.Vocabulary,
        ExIcons.ExamTimer, ExIcons.LevelUp, ExIcons.Home, ExIcons.Practice, ExIcons.Profile, ExIcons.Chevron,
        ExIcons.Monitor, ExIcons.Sun, ExIcons.Moon, ExIcons.Check, ExIcons.Close,
    )
    all.chunked(5).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { ExIconView(it, Examelon.colors.ink, size = 32.dp) } }
    }
}
