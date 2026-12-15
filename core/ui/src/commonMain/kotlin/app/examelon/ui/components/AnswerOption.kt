package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class OptionState { Default, Selected, Correct, Incorrect }

/**
 * One multiple-choice answer. Correct is a solid outline with a filled check; incorrect is a dashed outline with an
 * outlined cross and struck-through text; both carry a word. In exam mode only use Default and Selected.
 */
@Composable
fun AnswerOption(
    key: String,
    text: String,
    state: OptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.md)
    val source = remember { MutableInteractionSource() }
    val focused = source.keyboardFocused()
    val pressed by source.collectIsPressedAsState()
    val fill = when (state) {
        OptionState.Default -> c.surface
        OptionState.Selected -> c.brandSoft
        OptionState.Correct -> c.successSoft
        OptionState.Incorrect -> c.dangerSoft
    }
    val outline = when (state) {
        OptionState.Default -> c.borderStrong
        OptionState.Selected -> c.brand
        OptionState.Correct -> c.success
        OptionState.Incorrect -> c.danger
    }
    val a11y = when (state) {
        OptionState.Correct -> "Correct"
        OptionState.Incorrect -> "Your answer, incorrect"
        OptionState.Selected -> "Selected"
        OptionState.Default -> ""
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .focusRing(focused, c.focusRing, Radius.md)
            .tactile(outline, pressed && enabled, enabled, shape)
            .background(fill, shape)
            .drawOptionOutline(outline, state, Radius.md)
            .selectable(selected = state == OptionState.Selected, enabled = enabled, interactionSource = source, indication = null, role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { if (a11y.isNotEmpty()) stateDescription = a11y }
            .padding(horizontal = Space.s4, vertical = Space.s3),
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OptionKey(key, state)
        Text(
            text,
            Modifier.weight(1f),
            style = Examelon.type.body,
            color = c.ink,
            textDecoration = if (state == OptionState.Incorrect) TextDecoration.LineThrough else null,
        )
        when (state) {
            OptionState.Correct -> Text("Correct", style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.success)
            OptionState.Incorrect -> Text("Your answer", style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.danger)
            else -> {}
        }
    }
}

private fun Modifier.drawOptionOutline(color: Color, state: OptionState, radius: androidx.compose.ui.unit.Dp): Modifier =
    drawBehind {
        val w = (if (state == OptionState.Default) 1.dp else 2.dp).toPx()
        val effect = if (state == OptionState.Incorrect) PathEffect.dashPathEffect(floatArrayOf(10f, 6f)) else null
        drawRoundRect(
            color,
            topLeft = Offset(w / 2, w / 2),
            size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
            style = Stroke(w, pathEffect = effect),
        )
    }

@Composable
private fun OptionKey(key: String, state: OptionState) {
    val c = Examelon.colors
    val (fill, border, content) = when (state) {
        OptionState.Default -> Triple(Color.Transparent, c.borderStrong, c.inkMuted)
        OptionState.Selected -> Triple(c.brand, c.brand, c.onBrand)
        OptionState.Correct -> Triple(c.success, c.success, c.onSuccess)
        OptionState.Incorrect -> Triple(c.surface, c.danger, c.danger)
    }
    Box(
        Modifier.size(28.dp).background(fill, CircleShape).border(if (state == OptionState.Incorrect) 2.dp else 1.5.dp, border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            OptionState.Correct -> ExIconView(ExIcons.Check, content, size = 16.dp, strokeWidth = 2.5f)
            OptionState.Incorrect -> ExIconView(ExIcons.Close, content, size = 14.dp, strokeWidth = 2.5f)
            else -> Text(key, style = Examelon.type.heading2.copy(fontSize = 13.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold), color = content)
        }
    }
}

@Preview
@Composable
private fun AnswerOptionPreview() = ThemesSideBySide {
        AnswerOption("A", "It was cancelled.", OptionState.Default, {})
        AnswerOption("B", "It moved to Friday.", OptionState.Selected, {})
        AnswerOption("C", "It starts at noon.", OptionState.Correct, {})
        AnswerOption("D", "It is online only.", OptionState.Incorrect, {})
}
