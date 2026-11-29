package app.examelon.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ExIconView
import app.examelon.ui.components.ExIcons
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.TargetExamTag
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space

private class Exam(val name: String, val details: String)

/** The exams Examelon prepares for, with the skills each covers and its score scale. */
private val exams = listOf(
    Exam("TOEFL iBT", "4 skills · Score 1–6"),
    Exam("IELTS Academic", "4 skills · Band 0–9"),
    Exam("IELTS General Training", "4 skills · Band 0–9"),
    Exam("Cambridge B2 First", "4 skills · Cambridge English Scale"),
    Exam("Cambridge C1 Advanced", "4 skills · Cambridge English Scale"),
    Exam("Cambridge C2 Proficiency", "4 skills · Cambridge English Scale"),
    Exam("TOEIC Listening & Reading", "2 skills · Score 10–990"),
    Exam("Duolingo English Test", "Adaptive · Score 10–160"),
    Exam("PTE Academic", "4 skills · Score 10–90"),
    Exam("SVAR Spoken English", "Speaking only · 6 subscores"),
)

@Composable
fun TestsScreen(targetExam: String?, onOpenExam: (String) -> Unit) {
    ScreenScaffold("Tests", subtitle = "Mock tests that follow each exam’s format.") {
        if (LocalWideLayout.current) {
            Grid(exams) { exam -> ExamCard(exam, exam.name == targetExam) { onOpenExam(exam.name) } }
        } else {
            ListGroup(exams) { exam ->
                ListRow(
                    exam.name,
                    description = exam.details,
                    trailing = if (exam.name == targetExam) ({ TargetExamTag("Target") }) else null,
                    onClick = { onOpenExam(exam.name) },
                )
            }
        }
    }
}

@Composable
private fun ExamCard(exam: Exam, isTarget: Boolean, onClick: () -> Unit) {
    val c = Examelon.colors
    ExCard(Modifier.clickable(role = Role.Button, onClick = onClick), spacing = Space.s2) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            Text(exam.name, Modifier.weight(1f), style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = c.ink)
            if (isTarget) TargetExamTag("Target")
            ExIconView(ExIcons.Chevron, c.inkSubtle, size = Space.s5)
        }
        Text(exam.details, style = Examelon.type.caption, color = c.inkMuted)
    }
}

@Preview
@Composable
private fun TestsPreview() = PhoneScreens { TestsScreen("IELTS Academic", {}) }

@Preview
@Composable
private fun TestsWidePreview() = WideScreen { TestsScreen("IELTS Academic", {}) }
