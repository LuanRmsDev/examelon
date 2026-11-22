package app.examelon.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space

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
private fun MutableInteractionSource.keyboardFocused(): Boolean {
    val focused by collectIsFocusedAsState()
    return focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
}

/** The one primary action on a screen: `brand` fill, 48dp tall, `radius-md`. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val c = Examelon.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused = source.keyboardFocused()
    val fill = when {
        !enabled -> c.surfaceSunken
        pressed -> c.brandStrong
        else -> c.brand
    }
    val content = if (enabled) c.onBrand else c.inkSubtle
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SizeTap)
            .focusRing(focused, c.focusRing, Radius.md)
            .background(fill, RoundedCornerShape(Radius.md))
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { if (loading) contentDescription = "$text, in progress" },
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = content, strokeWidth = 2.5.dp)
        } else {
            Text(text, style = Examelon.type.bodyStrong, color = content)
        }
    }
}

/** Compact text action in brand color: "Show", "Hide". Keeps a 48dp touch target. */
@Composable
fun QuietAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = SizeTap, minHeight = SizeTap)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s3),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Examelon.type.label, color = if (enabled) Examelon.colors.brand else Examelon.colors.inkSubtle)
    }
}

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

/**
 * Text input: `surface` fill, `border-strong` outline, `radius-md`, 48dp tall.
 * The label sits above the field, or with [labelInside] it shows as a placeholder and stays the accessible name.
 */
@Composable
fun ExTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    labelInside: Boolean = false,
    error: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = Examelon.colors
    val t = Examelon.type
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        when {
            error != null -> c.danger
            focused -> c.brand
            else -> c.borderStrong
        },
        tween(150),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        if (!labelInside) Text(label, style = t.label, color = c.ink)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            interactionSource = source,
            textStyle = t.body.copy(color = c.ink),
            cursorBrush = SolidColor(c.brand),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            modifier = Modifier.fillMaxWidth().semantics {
                if (labelInside) contentDescription = label
                if (error != null) this.error(error)
            },
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = SizeTap)
                        .focusRing(focused, c.focusRing, Radius.md)
                        .background(if (enabled) c.surface else c.surfaceSunken, RoundedCornerShape(Radius.md))
                        .border(BorderStroke(if (error != null || focused) 2.dp else 1.dp, borderColor), RoundedCornerShape(Radius.md))
                        .padding(start = Space.s4, end = if (trailing != null) Space.s1 else Space.s4),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (labelInside && value.isEmpty()) Text(label, style = t.body, color = c.inkSubtle)
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
        if (error != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                AlertMark(c.danger, Modifier.padding(top = 2.dp))
                Text(error, style = t.caption.copy(lineHeight = 18.sp), color = c.danger)
            }
        }
    }
}

/** Two-option switch in a `surface-sunken` well; the selected option lifts onto `surface`. */
@Composable
fun SegmentedControl(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Examelon.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.surfaceSunken, RoundedCornerShape(Radius.md))
            .padding(Space.s1)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.s1),
    ) {
        options.forEachIndexed { i, option ->
            val selected = i == selectedIndex
            val source = remember { MutableInteractionSource() }
            val focused = source.keyboardFocused()
            val fill by animateColorAsState(if (selected) c.surface else Color.Transparent, tween(150))
            val shape = RoundedCornerShape(Radius.md - Space.s1 + 2.dp)
            Box(
                Modifier
                    .weight(1f)
                    .height(SizeTap)
                    .focusRing(focused, c.focusRing, 10.dp)
                    .then(if (selected) Modifier.shadow(1.dp, shape, ambientColor = c.shadowKey.copy(alpha = 0.08f), spotColor = c.shadowKey.copy(alpha = 0.08f)) else Modifier)
                    .background(fill, shape)
                    .then(if (selected) Modifier.border(1.dp, c.border, shape) else Modifier)
                    .selectable(selected = selected, enabled = enabled, role = Role.Tab, interactionSource = source, indication = null) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(option, style = Examelon.type.bodyStrong, color = if (selected) c.ink else c.inkMuted)
            }
        }
    }
}

/** `ExamTag`: small outlined tag naming an exam. Information, never tappable. */
@Composable
fun ExamTag(text: String, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Box(
        modifier
            .height(24.dp)
            .border(1.dp, c.borderStrong, RoundedCornerShape(Radius.sm))
            .padding(horizontal = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.inkMuted)
    }
}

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
