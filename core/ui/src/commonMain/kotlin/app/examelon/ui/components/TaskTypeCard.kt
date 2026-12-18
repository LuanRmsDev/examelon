package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

/**
 * One task type in Practice (a kind of question, such as "Dictation" or "Opinion essay"): its name, what the learner
 * does, how much there is, and the exams it prepares for, with the learner's [targetExam] first. Opens its sets.
 * [exams] and [targetExam] are display labels.
 */
@Composable
fun TaskTypeCard(title: String, description: String, detail: String?, exams: List<String>, targetExam: String?, onClick: () -> Unit) {
    val c = Examelon.colors
    ExCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text(title, style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = c.ink)
                if (description.isNotBlank()) Text(description, style = Examelon.type.body, color = c.inkMuted)
                detail?.let { Text(it, style = Examelon.type.caption, color = c.inkMuted) }
                PreparesFor(exams, target = targetExam)
            }
            ExIconView(ExIcons.Chevron, c.inkSubtle, size = Space.s5)
        }
    }
}

@Preview
@Composable
private fun TaskTypeCardPreview() = ThemesSideBySide {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        TaskTypeCard("Dictation", "Listen and type exactly what you hear.", "145 sets", listOf("PTE Academic", "TOEFL iBT"), "PTE Academic") {}
        TaskTypeCard("Collocations", "Words that go together, such as make a decision.", "8 sets", listOf("IELTS Academic"), null) {}
    }
}
