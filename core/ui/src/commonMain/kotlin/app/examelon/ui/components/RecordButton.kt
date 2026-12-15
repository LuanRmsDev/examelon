package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

enum class RecordState { Ready, Recording, Done, Checking }

/**
 * Round record button (72dp). Ready: speaking icon on `brand`, "Tap to answer". Recording: `danger` with a halo,
 * stop square and "0:23 / 0:45". Done: quiet button, "Record again". Checking: a spinner while the answer is scored.
 * With [enabled] false the button is locked: `surface-sunken` with `ink-subtle`, and [caption] says why ("Listen first").
 * [reduceMotion] swaps the pulse for a still halo.
 */
@Composable
fun RecordButton(
    state: RecordState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    elapsed: String = "0:00",
    allowed: String = "0:45",
    enabled: Boolean = true,
    caption: String? = null,
    reduceMotion: Boolean = false,
) {
    val c = Examelon.colors
    val source = remember { MutableInteractionSource() }
    val focused = source.keyboardFocused()
    val pressed by source.collectIsPressedAsState()
    val pulse = if (state == RecordState.Recording && !reduceMotion) {
        val t = rememberInfiniteTransition()
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse)).value
    } else 0f
    val locked = !enabled && state != RecordState.Checking
    val fill = when {
        locked -> c.surfaceSunken
        state == RecordState.Ready || state == RecordState.Checking -> c.brand
        state == RecordState.Recording -> c.danger
        else -> c.surface
    }
    val content = when {
        locked -> c.inkSubtle
        state == RecordState.Ready || state == RecordState.Checking -> c.onBrand
        state == RecordState.Recording -> c.onDanger
        else -> c.ink
    }
    val label = when (state) { RecordState.Ready -> "Start recording"; RecordState.Recording -> "Stop recording"; RecordState.Done -> "Record again"; RecordState.Checking -> "Checking your answer" }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        Box(
            Modifier
                .size(72.dp)
                .focusRing(focused, c.focusRing, 36.dp)
                .then(
                    if (state == RecordState.Recording) Modifier.drawHalo(c.dangerSoft, 6.dp + 3.dp * pulse)
                    else if (state == RecordState.Ready && !locked) Modifier.tactile(c.brandStrong, pressed, true, CircleShape)
                    else Modifier,
                )
                .background(fill, CircleShape)
                .then(if (state == RecordState.Done && !locked) Modifier.border(1.dp, c.borderStrong, CircleShape) else Modifier)
                .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            if (state == RecordState.Recording) {
                Box(Modifier.size(22.dp).background(content, RoundedCornerShape(Radius.sm)))
            } else if (state == RecordState.Checking) {
                CircularProgressIndicator(Modifier.size(28.dp), color = content, strokeWidth = 3.dp)
            } else {
                ExIconView(ExIcons.Speaking, content, size = 32.dp)
            }
        }
        val text = caption ?: when (state) {
            RecordState.Ready -> "Tap to answer"
            RecordState.Recording -> "$elapsed / $allowed"
            RecordState.Done -> "Record again"
            RecordState.Checking -> "Checking…"
        }
        Text(
            text,
            style = Examelon.type.label.copy(fontFeatureSettings = "tnum"),
            color = if (state == RecordState.Recording) c.danger else c.inkMuted,
        )
    }
}

private fun Modifier.drawHalo(color: Color, width: androidx.compose.ui.unit.Dp): Modifier =
    drawBehind { drawCircle(color, radius = size.minDimension / 2 + width.toPx()) }

@Preview
@Composable
private fun RecordButtonPreview() = ThemesSideBySide {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
            RecordButton(RecordState.Ready, {})
            RecordButton(RecordState.Recording, {}, elapsed = "0:23", reduceMotion = true)
            RecordButton(RecordState.Done, {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
            RecordButton(RecordState.Ready, {}, enabled = false, caption = "Listen first")
            RecordButton(RecordState.Checking, {}, enabled = false)
        }
}
