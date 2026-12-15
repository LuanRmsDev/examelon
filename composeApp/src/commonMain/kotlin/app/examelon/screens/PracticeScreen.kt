
package app.examelon.screens

import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ExIconView
import app.examelon.ui.components.ExIcons
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.components.SkillKind
import app.examelon.ui.components.SkillTile
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

/** One kind of practice: a skill, or two skills together. [id] tells the app what to open. */
class PracticeType(val id: String, val skills: List<SkillKind>, val name: String, val examples: String)

private val skillTypes = SkillKind.entries.zip(
    listOf(
        "Conversations, lectures, announcements",
        "Interviews, read aloud, free talk",
        "Passages, gap fills, matching headings",
        "Essays, emails, academic discussions",
        "Gap fills, sentence building, error spotting",
        "Word completion, word formation",
    ),
).map { (skill, examples) -> PracticeType(skill.name, listOf(skill), skill.label, examples) }

private val combinedTypes = listOf(
    PracticeType(LISTEN_AND_SPEAK, listOf(SkillKind.Listening, SkillKind.Speaking), "Listening & speaking", "Listen and repeat, retell a lecture"),
    PracticeType("ListeningWriting", listOf(SkillKind.Listening, SkillKind.Writing), "Listening & writing", "Dictation, summarize what you hear"),
    PracticeType("ReadingWriting", listOf(SkillKind.Reading, SkillKind.Writing), "Reading & writing", "Summarize a text, describe a chart"),
)

/** The id of "Listening & speaking", which opens Listen & repeat. */
const val LISTEN_AND_SPEAK = "ListeningSpeaking"

@Composable
fun PracticeScreen(onOpen: (PracticeType) -> Unit) {
    ScreenScaffold("Practice", subtitle = "Train one skill at a time, at your own pace.") {
        Section("Skills", skillTypes, onOpen)
        Section("Combined skills", combinedTypes, onOpen)
    }
}

@Composable
private fun Section(title: String, types: List<PracticeType>, onOpen: (PracticeType) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        SectionHeader(title)
        if (LocalWideLayout.current) {
            Grid(types) { PracticeCard(it) { onOpen(it) } }
        } else {
            ListGroup(types) { ListRow(it.name, description = it.examples, leading = { SkillTile(it.skills) }, onClick = { onOpen(it) }) }
        }
    }
}

@Composable
private fun PracticeCard(type: PracticeType, onClick: () -> Unit) {
    val c = Examelon.colors
    ExCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            SkillTile(type.skills)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                Text(type.name, style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = c.ink)
                Text(type.examples, style = Examelon.type.caption, color = c.inkMuted)
            }
            ExIconView(ExIcons.Chevron, c.inkSubtle, size = Space.s5)
        }
    }
}

@Preview
@Composable
private fun PracticePreview() = PhoneScreens { PracticeScreen({}) }

@Preview
@Composable
private fun PracticeWidePreview() = WideScreen { PracticeScreen({}) }
