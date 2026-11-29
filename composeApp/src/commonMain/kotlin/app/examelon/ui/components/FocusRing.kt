package app.examelon.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** `focus-ring`: a solid 2dp ring with a 2dp gap, drawn outside the control so layout never shifts. */
fun Modifier.focusRing(visible: Boolean, color: Color, radius: Dp): Modifier =
    if (!visible) this else drawBehind {
        val inset = 3.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(-inset, -inset),
            size = Size(size.width + inset * 2, size.height + inset * 2),
            cornerRadius = CornerRadius(radius.toPx() + inset),
            style = Stroke(2.dp.toPx()),
        )
    }

/** True when the control has focus from the keyboard. Mouse and touch focus does not draw the ring (`:focus-visible`). */
@Composable
internal fun MutableInteractionSource.keyboardFocused(): Boolean {
    val focused by collectIsFocusedAsState()
    return focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
}
