package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

enum class ListenState { Ready, Playing, Done }

/**
 * The round button that plays a clip, the sibling of [RecordButton] (72dp). Ready: play on `brand`, "Listen".
 * Playing: stop square, "Stop". Done: quiet button, "Listen again", once the clip has played to the end.
 * [enabled] false (while recording or checking) uses the locked look.
 */
@Composable
fun ListenButton(state: ListenState, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Examelon.colors
    val source = remember { MutableInteractionSource() }
    val focused = source.keyboardFocused()
    val pressed by source.collectIsPressedAsState()
    val fill = when {
        !enabled -> c.surfaceSunken
        state == ListenState.Done -> c.surface
        else -> c.brand
    }
    val content = when {
        !enabled -> c.inkSubtle
        state == ListenState.Done -> c.ink
        else -> c.onBrand
    }
    // Played and not playable again (a recording that plays once): say so, not "again".
    val spent = state == ListenState.Done && !enabled
    val label = when (state) { ListenState.Ready -> "Play the audio"; ListenState.Playing -> "Stop the audio"; ListenState.Done -> if (spent) "The audio has played" else "Play the audio again" }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        Box(
            Modifier
                .size(72.dp)
                .focusRing(focused, c.focusRing, 36.dp)
                .then(
                    if (enabled && state != ListenState.Done) Modifier.tactile(c.brandStrong, pressed, true, CircleShape)
                    else Modifier,
                )
                .background(fill, CircleShape)
                .then(if (enabled && state == ListenState.Done) Modifier.border(1.dp, c.borderStrong, CircleShape) else Modifier)
                .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            if (state == ListenState.Playing) Box(Modifier.size(22.dp).background(content, RoundedCornerShape(Radius.sm)))
            else PlayGlyph(content)
        }
        Text(
            when (state) { ListenState.Ready -> "Listen"; ListenState.Playing -> "Stop"; ListenState.Done -> if (spent) "Played" else "Listen again" },
            style = Examelon.type.label,
            color = Examelon.colors.inkMuted,
        )
    }
}

@Composable
private fun PlayGlyph(color: Color) = Canvas(Modifier.size(28.dp)) {
    val path = Path().apply {
        moveTo(size.width * 0.28f, size.height * 0.14f)
        lineTo(size.width * 0.88f, size.height * 0.5f)
        lineTo(size.width * 0.28f, size.height * 0.86f)
        close()
    }
    drawPath(path, color)
}

@Preview
@Composable
private fun ListenButtonPreview() = ThemesSideBySide {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
        ListenButton(ListenState.Ready, {})
        ListenButton(ListenState.Playing, {})
        ListenButton(ListenState.Done, {})
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s6)) { ListenButton(ListenState.Done, {}, enabled = false) }
}
