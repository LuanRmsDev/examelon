package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.surfacePressed

enum class ButtonKind { Secondary, Exam }

/** Secondary (`surface` with `border-strong`) and Exam (`exam` fill, only to enter or continue a timed mock test). */
@Composable
fun ExButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Secondary,
    enabled: Boolean = true,
    icon: ExIcon? = null,
) {
    val c = Examelon.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused = source.keyboardFocused()
    val shape = RoundedCornerShape(Radius.md)
    val fill = when {
        !enabled -> c.surfaceSunken
        kind == ButtonKind.Exam -> c.exam
        pressed -> c.surfacePressed
        else -> c.surface
    }
    val content = when {
        !enabled -> c.inkSubtle
        kind == ButtonKind.Exam -> c.onExam
        else -> c.ink
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(SizeTap)
            .focusRing(focused, c.focusRing, Radius.md)
            .tactile(if (kind == ButtonKind.Exam) c.examRaised else c.borderStrong, pressed && enabled, enabled, shape)
            .background(fill, shape)
            .then(if (kind == ButtonKind.Secondary && enabled) Modifier.border(1.dp, c.borderStrong, shape) else Modifier)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            ExIconView(icon, content, size = 20.dp)
            Box(Modifier.width(Space.s2))
        }
        Text(text, style = Examelon.type.bodyStrong, color = content)
    }
}

@Preview
@Composable
private fun ExButtonPreview() = ThemesSideBySide {
        ExButton("Review answers", {})
        ExButton("Start mock test", {}, kind = ButtonKind.Exam, icon = ExIcons.ExamTimer)
        ExButton("Review answers", {}, enabled = false)
}
