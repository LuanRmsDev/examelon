package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A soft 4dp glow around a field, drawn outside it so layout never shifts. With the 2dp state border it is the one focus or error mark. */
private fun Modifier.halo(color: Color?, radius: Dp): Modifier =
    if (color == null) this else drawBehind {
        val w = 4.dp.toPx()
        drawRoundRect(color, Offset(-w, -w), Size(size.width + w * 2, size.height + w * 2), CornerRadius(radius.toPx() + w))
    }

/**
 * Text input: `surface` fill, `border-strong` outline, `radius-md`, 48dp tall.
 * Focused: a 2dp `brand` border with a `brand-soft` glow. Error: a 2dp `danger` border with a `danger-soft` glow and the message below.
 * One mark each, so the field never shows two outlines.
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
    /** More than 1 turns the field into a multi-line text area of at least this many lines. */
    minLines: Int = 1,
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
            singleLine = minLines <= 1,
            minLines = minLines,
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
                        .halo(if (error != null) c.dangerSoft else if (focused) c.brandSoft else null, Radius.md)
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

@Preview
@Composable
private fun ExTextFieldPreview() = ThemesSideBySide {
        var email by remember { mutableStateOf("") }
        ExTextField(email, { email = it }, "Email", labelInside = true)
        ExTextField("maya@example", {}, "Email", error = "Enter a valid email address.")
        ExTextField("secret", {}, "Password", trailing = { QuietAction("Show", {}) })
}
