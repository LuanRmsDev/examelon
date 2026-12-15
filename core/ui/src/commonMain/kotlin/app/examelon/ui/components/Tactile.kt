package app.examelon.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The Lingo "3D" edge: a solid [edge] colored copy of the control sits [depth] below it; pressing sinks the control onto it. Use before `background`. */
fun Modifier.tactile(edge: Color, pressed: Boolean, visible: Boolean = true, shape: Shape, depth: Dp = 4.dp): Modifier =
    this
        .drawBehind {
            if (visible) {
                val outline = shape.createOutline(size, layoutDirection, this)
                translate(0f, depth.toPx()) { drawOutline(outline, edge) }
            }
        }
        .graphicsLayer { translationY = if (pressed && visible) depth.toPx() else 0f }
