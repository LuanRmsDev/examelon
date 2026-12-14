
package app.examelon.screens

import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ExIconView
import app.examelon.ui.components.ExIcons
import app.examelon.ui.components.Eyebrow
import app.examelon.ui.components.IconTile
import app.examelon.ui.components.LevelBadge
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.LoadingSpinner
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.components.SkillKind
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** "Good morning, Maya": by local hour, with the name only when we know it. */
fun greetingFor(hour: Int, firstName: String?): String {
    val part = when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }
    return if (firstName.isNullOrBlank()) part else "$part, $firstName"
}

/** What a finished placement test gives Home. */
data class Placement(
    val overall: String,
    val overallName: String,
    val source: String,
    val levels: List<Pair<SkillKind, String>>,
) {
    val lowest: SkillKind? get() = levels.minByOrNull { it.second }?.first
}

/** The learner's goal; every part is optional until they set it. */
data class Goal(val exam: String? = null, val score: String? = null, val date: String? = null)

@Composable
fun HomeScreen(
    greeting: String,
    placement: Placement?,
    goal: Goal,
    onStartPlacement: () -> Unit,
    onOpenTests: () -> Unit,
    onOpenPractice: () -> Unit,
    onPracticeSkill: (SkillKind) -> Unit,
    /** True until the server has said whether the learner has taken the placement test: Home waits instead of offering it again. */
    loadingLevel: Boolean = false,
    /** The level from the placement test and from each exam's mock test the learner has taken. */
    examLevels: List<ExamLevel> = emptyList(),
) {
    val wide = LocalWideLayout.current
    ScreenScaffold(
        title = greeting,
        titleStyle = if (wide) Examelon.type.displayL else Examelon.type.heading1,
        subtitle = if (placement == null) "Let’s find out where you stand." else "Here’s where you’re starting from.",
    ) {
        if (placement == null && loadingLevel) {
            Box(Modifier.fillMaxWidth().padding(vertical = Space.s8), contentAlignment = Alignment.Center) { LoadingSpinner() }
        } else if (placement == null) {
            val start = @Composable { GetStarted(onOpenTests, onOpenPractice) }
            if (hasRoomForTwoColumns()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                    Column(Modifier.weight(2f)) { PlacementCard(onStartPlacement) }
                    Column(Modifier.weight(1f)) { start() }
                }
            } else {
                PlacementCard(onStartPlacement)
                start()
            }
        } else {
            val side = @Composable {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s6)) {
                    placement.lowest?.let { Recommendation(it) { onPracticeSkill(it) } }
                    if (wide) GoalCard(goal)
                }
            }
            if (hasRoomForTwoColumns()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s6)) {
                    Column(Modifier.weight(2f), verticalArrangement = Arrangement.spacedBy(Space.s6)) { LevelCard(placement); ExamLevelsCard(examLevels) }
                    Column(Modifier.weight(1f)) { side() }
                }
            } else {
                LevelCard(placement)
                ExamLevelsCard(examLevels)
                side()
            }
        }
    }
}

@Composable
private fun PlacementCard(onStart: () -> Unit) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("Placement test")
            Text("Find your English level", style = Examelon.type.heading2, color = c.ink)
            Text("Four short parts: grammar, vocabulary, reading and listening. You get a level from A1 to C2 for each one.", style = Examelon.type.body, color = c.inkMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4)) {
            Detail(ExIcons.ExamTimer, "About 20 min")
            Detail(ExIcons.LevelUp, "4 skills")
        }
        PrimaryButton("Start placement test", onStart)
    }
}

@Composable
private fun Detail(icon: app.examelon.ui.components.ExIcon, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        ExIconView(icon, Examelon.colors.inkMuted, size = 16.dp)
        Text(text, style = Examelon.type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = Examelon.colors.inkMuted)
    }
}

@Composable
private fun GetStarted(onOpenTests: () -> Unit, onOpenPractice: () -> Unit) {
    val c = Examelon.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        SectionHeader("Get started")
        ListGroup(listOf(0, 1)) { i ->
            if (i == 0) ListRow(
                "Pick a target exam", description = "Get practice that matches your test",
                leading = { IconTile(c.brandSoft) { ExIconView(ExIcons.ExamTimer, c.onBrandSoft) } }, onClick = onOpenTests,
            ) else ListRow(
                "Practice a skill", description = "Listening, speaking, grammar and more",
                leading = { IconTile(c.brandSoft) { ExIconView(ExIcons.Practice, c.onBrandSoft) } }, onClick = onOpenPractice,
            )
        }
    }
}

@Composable
private fun LevelCard(p: Placement) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
            LevelBadge(p.overall, large = true)
            Column {
                Text(p.overallName, style = Examelon.type.heading2, color = c.ink)
                Text("Estimated level · ${p.source}", style = Examelon.type.caption, color = c.inkMuted)
            }
        }
        Grid(p.levels, minCell = 220.dp) { (skill, level) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
                IconTile(skill.soft(c), size = 36.dp) { ExIconView(skill.icon, skill.color(c), size = 20.dp) }
                Text(skill.label, Modifier.weight(1f), style = Examelon.type.bodyStrong, color = c.ink)
                LevelBadge(level)
            }
        }
        Text("An estimate from your test, not an official score. It changes when you take a test again.", style = Examelon.type.caption, color = c.inkMuted)
    }
}

/** A level for the placement test and one per exam taken, so a learner sees where they stand on each. Shown only once there is something to compare. */
@Composable
private fun ExamLevelsCard(levels: List<ExamLevel>) {
    if (levels.isEmpty()) return
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Text("Your level by exam", style = Examelon.type.heading3, color = c.ink)
        levels.forEach { l ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.name, style = Examelon.type.bodyStrong, color = c.ink)
                    Text(listOfNotNull(l.date, l.score?.let { "Estimated score $it" }).joinToString(" · "), style = Examelon.type.caption, color = c.inkMuted)
                }
                LevelBadge(l.cefr)
            }
        }
        Text("Each is from the last time you took that test.", style = Examelon.type.caption, color = c.inkMuted)
    }
}

@Composable
private fun Recommendation(skill: SkillKind, onPractice: () -> Unit) {
    ExCard(padding = Space.s5) {
        Eyebrow("Recommended")
        Text("${skill.label} is your lowest skill", style = Examelon.type.heading2, color = Examelon.colors.ink)
        ExButton("Practice ${skill.label.lowercase()}", onPractice)
    }
}

@Composable
private fun GoalCard(goal: Goal) {
    ExCard(padding = 0.dp, spacing = 0.dp) {
        Text("Your goal", Modifier.padding(Space.s4), style = Examelon.type.heading3, color = Examelon.colors.ink)
        ListGroupFlat(listOf("Exam" to goal.exam, "Target score" to goal.score, "Exam date" to goal.date))
    }
}

@Composable
private fun ListGroupFlat(rows: List<Pair<String, String?>>) {
    Column {
        rows.forEach { (label, value) -> ListRow(label, value = value ?: "Not set") }
    }
}

private val sample = Placement(
    "B2", "Upper intermediate", "Placement test",
    listOf(SkillKind.Listening to "B2", SkillKind.Speaking to "B1", SkillKind.Reading to "C1", SkillKind.Writing to "B2", SkillKind.Grammar to "B2", SkillKind.Vocabulary to "B2"),
)

@Preview
@Composable
private fun HomeNewUserPreview() = PhoneScreens { HomeScreen("Good afternoon", null, Goal(), {}, {}, {}, {}) }

@Preview
@Composable
private fun HomePlacedPreview() = PhoneScreens { HomeScreen("Good afternoon", sample, Goal(), {}, {}, {}, {}) }

@Preview
@Composable
private fun HomePlacedWidePreview() = WideScreen { HomeScreen("Good afternoon", sample, Goal("IELTS Academic", "Band 7.5", "Mar 14, 2027"), {}, {}, {}, {}) }
