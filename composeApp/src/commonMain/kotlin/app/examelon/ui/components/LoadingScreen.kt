package app.examelon.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space

/** The spinner used everywhere: large, in the brand color. */
@Composable
fun LoadingSpinner(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier.size(56.dp), color = Examelon.colors.brand, strokeWidth = 5.dp)
}

/** A whole screen while its data loads: nothing but the spinner, centered, and the back control when [onBack] is given. */
@Composable
fun LoadingScreen(onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().safeDrawingPadding()) {
        if (onBack != null) BackAction(onBack, Modifier.align(Alignment.TopStart).padding(Space.s4))
        LoadingSpinner(Modifier.align(Alignment.Center))
    }
}
