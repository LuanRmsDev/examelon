package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement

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

/** The learner's target exam: `exam-soft` fill with `on-exam-soft` text. Prefix "Target ·" where several exams are listed. */
@Composable
fun TargetExamTag(text: String, modifier: Modifier = Modifier, prefixed: Boolean = false) {
    val c = Examelon.colors
    Box(
        modifier.height(24.dp).background(c.examSoft, RoundedCornerShape(Radius.sm)).padding(horizontal = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (prefixed) "Target · $text" else text, style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.onExamSoft)
    }
}

@Preview
@Composable
private fun ExamTagPreview() = ThemesSideBySide {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) { ExamTag("TOEFL iBT"); ExamTag("DET"); TargetExamTag("IELTS Academic", prefixed = true) }
}
