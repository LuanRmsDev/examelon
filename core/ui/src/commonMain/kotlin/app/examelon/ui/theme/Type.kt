package app.examelon.ui.theme

import app.examelon.ui.resources.Res
import app.examelon.ui.resources.bricolage_grotesque_bold
import app.examelon.ui.resources.bricolage_grotesque_semibold
import app.examelon.ui.resources.instrument_sans_regular
import app.examelon.ui.resources.instrument_sans_semibold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font

/** Type styles from tokens.json. Display is Bricolage Grotesque, everything people read is Instrument Sans. */
@Immutable
class ExamelonType(
    val displayXl: TextStyle,
    val displayL: TextStyle,
    val scoreXl: TextStyle,
    val scoreM: TextStyle,
    val heading1: TextStyle,
    val heading2: TextStyle,
    val heading3: TextStyle,
    val bodyL: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
)

@Composable
fun rememberExamelonType(): ExamelonType {
    val display = FontFamily(
        Font(Res.font.bricolage_grotesque_semibold, FontWeight.SemiBold),
        Font(Res.font.bricolage_grotesque_bold, FontWeight.Bold),
    )
    val text = FontFamily(
        Font(Res.font.instrument_sans_regular, FontWeight.Normal),
        Font(Res.font.instrument_sans_semibold, FontWeight.SemiBold),
    )
    return remember(display, text) {
        ExamelonType(
            displayXl = style(display, FontWeight.Bold, 44, 48, (-0.02).em),
            displayL = style(display, FontWeight.Bold, 34, 40, (-0.015).em),
            // Scores and timers use tabular numerals so digits don't jitter (tokens: score-xl, score-m).
            scoreXl = style(display, FontWeight.Bold, 64, 64, (-0.03).em).copy(fontFeatureSettings = "tnum"),
            scoreM = style(display, FontWeight.Bold, 28, 32, (-0.01).em).copy(fontFeatureSettings = "tnum"),
            heading1 = style(display, FontWeight.Bold, 26, 32, (-0.01).em),
            heading2 = style(display, FontWeight.SemiBold, 20, 26),
            heading3 = style(text, FontWeight.SemiBold, 17, 22),
            bodyL = style(text, FontWeight.Normal, 17, 27),
            body = style(text, FontWeight.Normal, 15, 22),
            bodyStrong = style(text, FontWeight.SemiBold, 15, 22),
            label = style(text, FontWeight.SemiBold, 13, 18, 0.01.em),
            caption = style(text, FontWeight.Normal, 12, 16),
        )
    }
}

private fun style(family: FontFamily, weight: FontWeight, size: Int, line: Int, spacing: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing)
