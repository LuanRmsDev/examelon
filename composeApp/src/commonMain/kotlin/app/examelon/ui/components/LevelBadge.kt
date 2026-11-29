package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.ui.tooling.preview.Preview

/** `LevelBadge`: pill carrying the CEFR level's name, so color never carries meaning alone. */
@Composable
fun LevelBadge(level: String, fill: Color, content: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .defaultMinSize(minWidth = 44.dp)
            .height(28.dp)
            .background(fill, CircleShape)
            .padding(horizontal = Space.s3),
        contentAlignment = Alignment.Center,
    ) {
        Text(level, style = Examelon.type.heading2.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold), color = content)
    }
}

/** The CEFR ramp, A1 to C2: the chameleon changing color as the learner grows. Each step rises a little. */
@Composable
fun LevelRamp(modifier: Modifier = Modifier) {
    val c = Examelon.colors
    val steps = listOf(
        Triple("A1", c.levelA1, c.onLevelA1),
        Triple("A2", c.levelA2, c.onLevelA2),
        Triple("B1", c.levelB1, c.onLevelB1),
        Triple("B2", c.levelB2, c.onLevelB2),
        Triple("C1", c.levelC1, c.onLevelC1),
        Triple("C2", c.levelC2, c.onLevelC2),
    )
    val rise = 5.dp
    Row(
        modifier.height(28.dp + rise * (steps.size - 1)).semantics(mergeDescendants = true) { contentDescription = "Levels A1 to C2" },
        horizontalArrangement = Arrangement.spacedBy(Space.s1 + 2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        steps.forEachIndexed { i, (name, fill, on) ->
            LevelBadge(name, fill, on, Modifier.padding(bottom = rise * i))
        }
    }
}

/** Provisional level: no ramp color, a dashed `border-strong` outline on `surface` says "not confirmed yet". */
@Composable
fun ProvisionalBadge(level: String, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
    val border = c.borderStrong
    Box(
        modifier
            .defaultMinSize(minWidth = 44.dp)
            .height(28.dp)
            .background(c.surface, CircleShape)
            .drawDashedOutline(border, dash)
            .padding(horizontal = Space.s3)
            .semantics(mergeDescendants = true) { contentDescription = "$level, provisional" },
        contentAlignment = Alignment.Center,
    ) {
        Text(level, style = Examelon.type.heading2.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold), color = c.ink)
    }
}

private fun Modifier.drawDashedOutline(color: Color, effect: PathEffect, width: Float = 3f): Modifier =
    this.then(Modifier.drawWithRoundedOutline(color, effect, width))

private fun Modifier.drawWithRoundedOutline(color: Color, effect: PathEffect, width: Float): Modifier =
    drawBehind {
        val r = size.height / 2
        drawRoundRect(
            color,
            topLeft = Offset(width / 2, width / 2),
            size = androidx.compose.ui.geometry.Size(size.width - width, size.height - width),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r),
            style = Stroke(width, pathEffect = effect),
        )
    }

/** Level badge colored from the CEFR ramp by its code (A1 to C2). [large] is the overall level on result and home cards. */
@Composable
fun LevelBadge(level: String, modifier: Modifier = Modifier, large: Boolean = false) {
    val c = Examelon.colors
    val (fill, on) = when (level) {
        "A1" -> c.levelA1 to c.onLevelA1
        "A2" -> c.levelA2 to c.onLevelA2
        "B1" -> c.levelB1 to c.onLevelB1
        "B2" -> c.levelB2 to c.onLevelB2
        "C1" -> c.levelC1 to c.onLevelC1
        else -> c.levelC2 to c.onLevelC2
    }
    if (!large) return LevelBadge(level, fill, on, modifier)
    Box(
        modifier.defaultMinSize(minWidth = 64.dp).height(48.dp).background(fill, CircleShape).padding(horizontal = Space.s5),
        contentAlignment = Alignment.Center,
    ) {
        Text(level, style = Examelon.type.heading1, color = on)
    }
}

@Preview
@Composable
private fun LevelBadgePreview() = ThemesSideBySide {
        LevelRamp()
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s3)) { LevelBadge("B2", Examelon.colors.levelB2, Examelon.colors.onLevelB2); ProvisionalBadge("B1") }
}
