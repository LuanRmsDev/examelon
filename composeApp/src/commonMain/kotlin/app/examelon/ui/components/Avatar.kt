package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.examelon.ui.theme.Examelon

/** Initials from a name ("Maya Santos" gives "MS") or, with no name, the first letter of the email. */
fun initialsOf(name: String?, email: String?): String {
    val words = name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
    return when {
        words.size >= 2 -> "${words.first().first()}${words.last().first()}"
        words.size == 1 -> words.first().take(2)
        else -> email?.firstOrNull()?.toString() ?: ""
    }.uppercase()
}

/** Initials on `brand-soft`, in the display font. Decorative: the name sits next to it. */
@Composable
fun Avatar(initials: String, modifier: Modifier = Modifier, size: Dp = 64.dp) {
    val c = Examelon.colors
    Box(modifier.size(size).background(c.brandSoft, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Text(
            initials,
            style = Examelon.type.heading2.copy(fontSize = (size.value * 0.34f).sp, lineHeight = (size.value * 0.4f).sp, fontWeight = FontWeight.Bold),
            color = c.onBrandSoft,
        )
    }
}

@Preview
@Composable
private fun AvatarPreview() = ThemesSideBySide {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar("MS", size = 64.dp); Avatar("MS", size = 40.dp); Avatar("MS", size = 32.dp)
    }
}
