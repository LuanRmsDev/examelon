package app.examelon.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Lingo "3D" edge: a solid [edge] colored copy of the control sits [depth] below it. Pressing sinks the control onto it at once;
 * letting go springs it back up with a small bounce. Use before `background`.
 */
@Composable
fun Modifier.tactile(edge: Color, pressed: Boolean, visible: Boolean = true, shape: Shape, depth: Dp = 4.dp): Modifier {
    val sink by animateDpAsState(
        if (pressed && visible) depth else 0.dp,
        spring(dampingRatio = if (pressed) Spring.DampingRatioNoBouncy else Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
    )
    return this
        .drawBehind {
            if (visible) {
                val outline = shape.createOutline(size, layoutDirection, this)
                translate(0f, depth.toPx()) { drawOutline(outline, edge) }
            }
        }
        .graphicsLayer { translationY = sink.toPx() }
}
