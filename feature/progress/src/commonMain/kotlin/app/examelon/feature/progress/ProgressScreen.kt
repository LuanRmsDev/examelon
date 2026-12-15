package app.examelon.feature.progress

import app.examelon.shared.api.LevelSnapshot
import app.examelon.shared.api.SkillLevel
import app.examelon.shared.api.TestResult
import app.examelon.shared.level.Cefr
import app.examelon.ui.components.ErrorScreen
import app.examelon.shared.api.TestKinds
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.LevelBadge
import app.examelon.ui.components.ListGroup
import app.examelon.ui.components.ListRow
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.SectionHeader
import app.examelon.ui.components.cefrName
import app.examelon.ui.components.dateOf
import app.examelon.ui.components.skillKindOf
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ProgressScreen(onBack: () -> Unit, onStartPlacement: () -> Unit, onOpenReview: (String) -> Unit = {}) {
    val model = koinViewModel<ProgressViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    ProgressContent(state, onBack, onStartPlacement, onRetry = { model.onIntent(ProgressIntent.Load) }, onOpenReview = onOpenReview)
}

@Composable
fun ProgressContent(state: ProgressState, onBack: () -> Unit, onStartPlacement: () -> Unit, onRetry: () -> Unit, onOpenReview: (String) -> Unit = {}) {
    val progress = state.progress
    if (progress == null) {
        if (state.failed) ErrorScreen("Your progress could not load.", onRetry = onRetry, onBack = onBack, title = "We couldn't load your progress")
        else LoadingScreen(onBack)
        return
    }
    FeatureScaffold(title = "Your progress", subtitle = "Estimated levels from your tests", onBack = onBack) {
        val current = progress.current
        if (current == null) {
            Empty(onStartPlacement)
        } else {
            Current(current)
            History(progress.history)
            Results(progress.results, onOpenReview)
        }
    }
}

/** Every time the learner took one kind of test, newest first: [exam] is `placement` or an exam code. Each one with a review opens it. */
@Composable
fun PastTestsScreen(exam: String, name: String, onBack: () -> Unit, onOpenReview: (String) -> Unit) {
    val model = koinViewModel<ProgressViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val progress = state.progress
    if (progress == null) {
        if (state.failed) ErrorScreen("Your tests could not load.", onRetry = { model.onIntent(ProgressIntent.Load) }, onBack = onBack, title = "We couldn't load your tests")
        else LoadingScreen(onBack)
        return
    }
    val tests = progress.results.filter { isPastTestOf(it, exam) }
    FeatureScaffold(title = name, subtitle = "Your past tests, newest first", onBack = onBack) {
        if (tests.isEmpty()) {
            Text("You have not taken this test yet.", style = Examelon.type.body, color = Examelon.colors.inkMuted)
        } else {
            ListGroup(tests) { r ->
                ListRow(
                    dateOf(r.takenAt),
                    description = listOfNotNull(
                        r.durationSec.takeIf { it > 0 }?.let { "${(it + 59) / 60} min" },
                        r.examScore?.let { "Estimated score $it" },
                        "Answers not kept".takeIf { !r.hasReview },
                    ).joinToString(" · "),
                    value = r.overall.cefr,
                    onClick = if (r.hasReview) ({ onOpenReview(r.id) }) else null,
                )
            }
        }
    }
}

/** True when [result] is of the kind [exam] names: `placement` for the placement test, otherwise an exam code for that exam's mock test. */
fun isPastTestOf(result: TestResult, exam: String): Boolean =
    if (exam == TestKinds.PLACEMENT) result.kind == TestKinds.PLACEMENT else result.kind == TestKinds.MOCK && result.exam == exam

@Composable
private fun Empty(onStart: () -> Unit) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Text("No level yet", style = Examelon.type.heading2, color = c.ink)
        Text("Take the placement test to see your level in each skill. Your results and how they change will appear here.", style = Examelon.type.body, color = c.inkMuted)
        PrimaryButton("Take the placement test", onStart, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Current(snapshot: LevelSnapshot) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
            LevelBadge(snapshot.overall.cefr, large = true)
            Column {
                Text(cefrName(snapshot.overall.cefr), style = Examelon.type.heading2, color = c.ink)
                Text("Overall · since ${dateOf(snapshot.changedAt)}", style = Examelon.type.caption, color = c.inkMuted)
            }
        }
        snapshot.skills.forEach { s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
                Text(skillLabel(s.skill), Modifier.weight(1f), style = Examelon.type.bodyStrong, color = c.ink)
                LevelBadge(s.cefr)
            }
        }
        Text("Levels change only when you take a test. They are estimates, not official scores.", style = Examelon.type.caption, color = c.inkMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun History(history: List<LevelSnapshot>) {
    val c = Examelon.colors
    var series by remember { mutableStateOf("overall") }
    val skills = history.flatMap { h -> h.skills.map { it.skill } }.distinct().sorted()
    val options = listOf("overall") + skills
    val selected = if (series in options) series else "overall"
    val points = history.mapNotNull { h -> levelOf(h, selected)?.let { h.changedAt to it } }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        SectionHeader("Level over time")
        if (options.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                options.forEach { o ->
                    val on = o == selected
                    Text(
                        skillLabel(o),
                        Modifier.defaultMinSize(minHeight = SizeTap)
                            .background(if (on) c.brandSoft else c.surface, RoundedCornerShape(Radius.md))
                            .border(1.dp, if (on) c.brand else c.borderStrong, RoundedCornerShape(Radius.md))
                            .clickable(role = Role.Button) { series = o }
                            .padding(horizontal = Space.s3, vertical = Space.s2),
                        style = Examelon.type.label, color = if (on) c.brand else c.ink,
                    )
                }
            }
        }
        if (points.size < 2) {
            Text("The graph appears after your second test.", style = Examelon.type.caption, color = c.inkMuted)
        } else {
            LevelChart(points.map { it.second.score })
        }
        // The same numbers as a table: colour and a drawn line are never the only way to read them.
        ListGroup(points.asReversed()) { (at, level) -> ListRow(dateOf(at), value = level.cefr) }
    }
}

/** A line over six equal rows, one for each CEFR level. A score is placed inside its row by how far it is through that level. */
@Composable
private fun LevelChart(scores: List<Int>) {
    val c = Examelon.colors
    val rowHeight = 30.dp
    val levels = Cefr.entries.reversed()
    Row(Modifier.fillMaxWidth().height(rowHeight * levels.size), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
        Column(Modifier.width(28.dp)) {
            levels.forEach { Text(it.name, Modifier.height(rowHeight), style = Examelon.type.caption, color = c.inkMuted) }
        }
        val grid = c.border
        val line = c.brand
        Canvas(Modifier.weight(1f).height(rowHeight * levels.size)) {
            val rows = levels.size
            for (i in 0..rows) drawLine(grid, Offset(0f, size.height * i / rows), Offset(size.width, size.height * i / rows), strokeWidth = 1f)
            fun y(score: Int): Float {
                val level = Cefr.from(score)
                val within = (score - level.start).toFloat() / level.width
                return size.height * (1f - (level.ordinal + within) / rows)
            }
            val inset = 10f // keeps the first and last dot inside the frame
            fun x(i: Int) = if (scores.size == 1) size.width / 2 else inset + (size.width - 2 * inset) * i / (scores.size - 1)
            val path = Path()
            scores.forEachIndexed { i, s -> if (i == 0) path.moveTo(x(i), y(s)) else path.lineTo(x(i), y(s)) }
            drawPath(path, line, style = Stroke(width = 4f, cap = StrokeCap.Round))
            scores.forEachIndexed { i, s -> drawCircle(line, 7f, Offset(x(i), y(s))) }
        }
    }
}

@Composable
private fun Results(results: List<TestResult>, onOpenReview: (String) -> Unit) {
    if (results.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        SectionHeader("Your tests")
        ListGroup(results) { r ->
            ListRow(
                if (r.kind == "placement") "Placement test" else "Mock test",
                description = "${dateOf(r.takenAt)}${if (r.durationSec > 0) " · ${(r.durationSec + 59) / 60} min" else ""}",
                value = r.overall.cefr,
                // A test with a review can be opened to see what was right and wrong.
                onClick = if (r.hasReview) ({ onOpenReview(r.id) }) else null,
            )
        }
    }
}

private fun levelOf(h: LevelSnapshot, series: String): SkillLevel? = if (series == "overall") h.overall else h.skills.firstOrNull { it.skill == series }

fun skillLabel(code: String): String = if (code == "overall") "Overall" else skillKindOf(code)?.label ?: code.replaceFirstChar { it.uppercase() }
