package app.examelon.placement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.examelon.audio.rememberAudioPlayer
import app.examelon.exercises.ExerciseIntent
import app.examelon.exercises.ItemBlock
import app.examelon.shared.api.PlacementResult
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.LevelBadge
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.ProgressTrack
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.SkillKind
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import org.koin.compose.viewmodel.koinViewModel

/** The names of the CEFR levels, for the result. */
fun cefrName(code: String): String = when (code) {
    "A1" -> "Beginner"
    "A2" -> "Elementary"
    "B1" -> "Intermediate"
    "B2" -> "Upper intermediate"
    "C1" -> "Advanced"
    else -> "Proficient"
}

/** The app's skill kind for a skill code from the server, or null for one the app has no card for. */
fun skillKindOf(code: String): SkillKind? = when (code) {
    "listening" -> SkillKind.Listening
    "speaking" -> SkillKind.Speaking
    "reading" -> SkillKind.Reading
    "writing" -> SkillKind.Writing
    "grammar" -> SkillKind.Grammar
    "vocabulary" -> SkillKind.Vocabulary
    else -> null
}

@Composable
fun PlacementScreen(onBack: () -> Unit, onFinished: () -> Unit) {
    val viewModel = koinViewModel<PlacementViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player = rememberAudioPlayer()
    DisposableEffect(player) { onDispose { player.stop() } }
    PlacementContent(state, viewModel::onIntent, onBack, onFinished, onPlay = { player.play(it) })
}

@Composable
fun PlacementContent(state: PlacementState, onIntent: (PlacementIntent) -> Unit, onBack: () -> Unit, onFinished: () -> Unit, onPlay: (String) -> Unit = {}) {
    var confirmLeave by remember { mutableStateOf(false) }
    // Leaving mid-test gives the attempt up (it was counted when it started), so ask first.
    val leave = { if (state.step == PlacementStep.PLAYING) confirmLeave = true else onBack() }
    when (state.step) {
        PlacementStep.STARTING, PlacementStep.SUBMITTING -> {
            LoadingScreen(null)
            return
        }
        PlacementStep.START_FAILED, PlacementStep.SUBMIT_FAILED -> {
            val sending = state.step == PlacementStep.SUBMIT_FAILED
            ErrorScreen(
                message = state.message ?: if (sending) "Your answers could not be sent." else "The test could not start.",
                title = if (sending) "We couldn't send your answers" else "We couldn't start the test",
                onRetry = { onIntent(PlacementIntent.Retry) },
                onBack = if (sending) null else onBack,
                secondaryLabel = if (sending) "Review my answers" else null,
                onSecondary = if (sending) { { onIntent(PlacementIntent.KeepEditing) } } else null,
            )
            return
        }
        else -> Unit
    }
    FeatureScaffold(
        title = "Placement test",
        subtitle = if (state.step == PlacementStep.RESULT) "Your estimated level" else null,
        onBack = if (state.step == PlacementStep.RESULT) null else leave,
        headerTrailing = {
            if (state.step == PlacementStep.PLAYING) {
                Text("Question ${state.position + 1} of ${state.questions.size}", style = Examelon.type.label, color = Examelon.colors.inkMuted)
            }
        },
    ) {
        when (state.step) {
            PlacementStep.INTRO -> Intro { onIntent(PlacementIntent.Start) }
            PlacementStep.PLAYING -> Playing(state, onIntent, onPlay)
            PlacementStep.RESULT -> state.result?.let { Result(it, onFinished) }
            else -> Unit // drawn full screen above
        }
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave the test?") },
            text = { Text("Your answers will be lost, and today's free test is already used. Premium learners can start again at once.") },
            confirmButton = { TextButton({ confirmLeave = false; onBack() }) { Text("Leave") } },
            dismissButton = { TextButton({ confirmLeave = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun Intro(onStart: () -> Unit) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Text("Find your English level", style = Examelon.type.heading2, color = c.ink)
        Text(
            "Four short parts, each a little harder: grammar, vocabulary, reading and listening. It takes about 20 minutes, " +
                "and you can skip a question you are not sure about.",
            style = Examelon.type.body, color = c.inkMuted,
        )
        Text("• Find a quiet place, and use headphones for the listening part.", style = Examelon.type.body, color = c.inkMuted)
        Text("• It counts as your free test for today from the moment you start.", style = Examelon.type.body, color = c.inkMuted)
        Text("• Speaking and writing are not part of this test yet.", style = Examelon.type.body, color = c.inkMuted)
        Text("The result is an estimate, not an official score.", style = Examelon.type.caption, color = c.inkMuted)
        PrimaryButton("Start the test", onStart, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Playing(state: PlacementState, onIntent: (PlacementIntent) -> Unit, onPlay: (String) -> Unit) {
    val q = state.current ?: return
    val session = state.session ?: return
    val part = session.parts[q.part]
    val c = Examelon.colors
    ProgressTrack((state.position + 1f) / state.questions.size, c.brand, "Progress", state.position + 1, state.questions.size)
    skillKindOf(part.skill)?.let { Row(Modifier.padding(top = Space.s1)) { SkillChip(it) } }
    if (part.set.instructions.isNotBlank()) Text(part.set.instructions, style = Examelon.type.caption, color = c.inkMuted)
    part.set.passage?.let { ExCard { Text(it, style = Examelon.type.body, color = c.ink) } }
    ItemBlock(
        q.item, state.answers[q.key].orEmpty(),
        onIntent = { intent ->
            when (intent) {
                is ExerciseIntent.Choose -> onIntent(PlacementIntent.Choose(q.part, intent.item, intent.optionId))
                is ExerciseIntent.SetSlot -> onIntent(PlacementIntent.SetSlot(q.part, intent.item, intent.slot, intent.text))
                is ExerciseIntent.AddPiece -> onIntent(PlacementIntent.AddPiece(q.part, intent.item, intent.optionId))
                is ExerciseIntent.RemovePiece -> onIntent(PlacementIntent.RemovePiece(q.part, intent.item, intent.optionId))
                else -> Unit
            }
        },
        onPlay = onPlay,
    )
    if (state.isLast && state.unanswered > 0) {
        Text("You left ${state.unanswered} ${if (state.unanswered == 1) "question" else "questions"} blank.", style = Examelon.type.caption, color = c.inkMuted)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
        if (state.position > 0) QuietAction("Previous", { onIntent(PlacementIntent.Previous) })
        if (state.isLast) PrimaryButton("Finish the test", { onIntent(PlacementIntent.Submit) }, Modifier.weight(1f))
        else PrimaryButton("Next", { onIntent(PlacementIntent.Next) }, Modifier.weight(1f))
    }
}

@Composable
private fun Result(out: PlacementResult, onFinished: () -> Unit) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
            LevelBadge(out.result.overall.cefr, large = true)
            Column {
                Text(cefrName(out.result.overall.cefr), style = Examelon.type.heading2, color = c.ink)
                Text("Estimated level", style = Examelon.type.caption, color = c.inkMuted)
            }
        }
        out.result.skills.forEach { s ->
            val kind = skillKindOf(s.skill)
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
                Text(kind?.label ?: s.skill.replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = Examelon.type.bodyStrong, color = c.ink)
                LevelBadge(s.cefr)
            }
        }
        Text(
            "You answered ${out.answered} of ${out.total} questions. This is an estimate from one test, not an official score. " +
                "Speaking and writing are not part of it yet.",
            style = Examelon.type.caption, color = c.inkMuted,
        )
        PrimaryButton("Done", onFinished, Modifier.fillMaxWidth())
    }
}
