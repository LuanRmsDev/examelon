package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * A whole screen for a failure: what went wrong, a "Try again" button, and optionally a second action ([secondaryLabel], for example
 * "Review my answers" when sending an exam failed) and the back control. Nothing else is shown, so the learner is never left in front of a half-empty screen.
 */
@Composable
fun ErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    title: String = "Something went wrong",
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    retryLabel: String = "Try again",
) {
    val c = Examelon.colors
    Box(modifier.fillMaxSize().safeDrawingPadding()) {
        if (onBack != null) FeatureBackAction(onBack)
        // Centered while it fits; on a short window (a phone on its side) it scrolls, and it starts below the back control.
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = if (onBack != null) Space.s16 else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                Modifier.widthIn(max = PageWidth.Narrow).padding(Space.s6),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.s4),
            ) {
            Text(title, style = Examelon.type.heading2, color = c.ink, textAlign = TextAlign.Center)
            Text(message, style = Examelon.type.body, color = c.inkMuted, textAlign = TextAlign.Center)
            PrimaryButton(retryLabel, onRetry)
            if (secondaryLabel != null && onSecondary != null) QuietAction(secondaryLabel, onSecondary)
            }
        }
    }
}
