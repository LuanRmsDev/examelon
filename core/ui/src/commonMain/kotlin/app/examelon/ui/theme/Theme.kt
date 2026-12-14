package app.examelon.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/** Radii from tokens.json. */
object Radius {
    val sm = 6.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

/** Spacing on the 4px grid, from tokens.json. */
object Space {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
    val s10 = 40.dp
    val s16 = 64.dp
}

val SizeTap = 48.dp

private val LocalExamelonType = staticCompositionLocalOf<ExamelonType> { error("ExamelonTheme missing") }

object Examelon {
    val colors: ExamelonColors
        @Composable @ReadOnlyComposable get() = LocalExamelonColors.current
    val type: ExamelonType
        @Composable @ReadOnlyComposable get() = LocalExamelonType.current
}

@Composable
fun ExamelonTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkColors else LightColors
    // Material components we still use (ripples, text selection) pick up the brand through this scheme.
    val scheme = if (darkTheme) {
        darkColorScheme(primary = c.brand, onPrimary = c.onBrand, background = c.canvas, surface = c.surface, onSurface = c.ink, error = c.danger)
    } else {
        lightColorScheme(primary = c.brand, onPrimary = c.onBrand, background = c.canvas, surface = c.surface, onSurface = c.ink, error = c.danger)
    }
    CompositionLocalProvider(
        LocalExamelonColors provides c,
        LocalExamelonType provides rememberExamelonType(),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
