package app.examelon.speaking

import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.BackAction
import app.examelon.ui.components.LoadingScreen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.examelon.audio.rememberAudioRecorder
import app.examelon.listenrepeat.Message
import app.examelon.listenrepeat.WordChips
import app.examelon.listenrepeat.formatTime
import app.examelon.shared.api.SpeakingFeedback
import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingTask
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.shared.examLabels
import app.examelon.ui.components.ExamTag
import app.examelon.ui.components.PreparesFor
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.ProgressTrack
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.RecordButton
import app.examelon.ui.components.RecordState
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.SkillKind
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** Speaking practice: the route. It owns the microphone; the ViewModel asks for it with effects. */
@Composable
fun SpeakingScreen(onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val recorder = rememberAudioRecorder()
    val viewModel = koinViewModel<SpeakingViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.onIntent(SpeakingIntent.Open)
        viewModel.effects.collect { effect ->
            when (effect) {
                SpeakingEffect.StartRecorder -> launch { viewModel.onIntent(SpeakingIntent.RecorderStarted(recorder.start())) }
                SpeakingEffect.StopRecorder -> launch { viewModel.onIntent(SpeakingIntent.RecorderStopped(recorder.stop())) }
                SpeakingEffect.CancelRecorder -> recorder.cancel()
            }
        }
    }
    // The screen going away takes the microphone with it.
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }
    SpeakingContent(state, viewModel::onIntent, onBack = { viewModel.onIntent(SpeakingIntent.Close); onBack() }, onOpenHistory = onOpenHistory)
}

/** The screen itself: draws [state] and reports what the learner does as intents. Previewable and testable. */
/** Nothing of a learner's answers is stored for now (a product decision), so there is no history to open. Turn on together with `recordAttempts` on the server. */
private const val SHOW_HISTORY = false

@Composable
fun SpeakingContent(state: SpeakingState, onIntent: (SpeakingIntent) -> Unit, onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val c = Examelon.colors
    if (state.step == SpeakingStep.LOADING) {
        LoadingScreen({ onIntent(SpeakingIntent.BackToTasks) })
        return
    }
    if (state.step == SpeakingStep.LOAD_FAILED) {
        ErrorScreen(state.message ?: "The prompts could not load.", { onIntent(SpeakingIntent.Reload) }, { onIntent(SpeakingIntent.BackToTasks) }, title = "We couldn't load the prompts")
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.s4, vertical = Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s6),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BackAction(if (state.step == SpeakingStep.CHOOSE) onBack else { { onIntent(SpeakingIntent.BackToTasks) } }, enabled = state.step != SpeakingStep.SCORING)
                if (state.step == SpeakingStep.CHOOSE) { if (SHOW_HISTORY) QuietAction("My answers", onOpenHistory) else Box {} }
                else if (state.total > 0) Text("Prompt ${state.number} of ${state.total}", style = Examelon.type.label, color = c.inkMuted)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text("Speaking", style = Examelon.type.heading1, color = c.ink)
                Text("Record an answer and see how you did.", style = Examelon.type.body, color = c.inkMuted)
                Row(Modifier.padding(top = Space.s2)) { SkillChip(SkillKind.Speaking) }
            }
            when (state.step) {
                SpeakingStep.CHOOSE -> ChooseTask(onIntent)
                SpeakingStep.LOADING -> Unit // drawn full screen above
                SpeakingStep.LOAD_FAILED -> Unit // drawn full screen above
                SpeakingStep.NO_PROMPTS -> Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
                    Text("There are no prompts for this task yet. Check back soon, or try the other task.", style = Examelon.type.body, color = c.inkMuted)
                    ExButton("Choose another task", { onIntent(SpeakingIntent.BackToTasks) })
                }
                else -> Practice(state, onIntent)
            }
        }
    }
}

@Composable
private fun ChooseTask(onIntent: (SpeakingIntent) -> Unit) {
    val c = Examelon.colors
    taskGroups.forEach { (heading, tasks) ->
        Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
            Text(heading, style = Examelon.type.heading2, color = c.ink)
            tasks.forEach { TaskCard(it, onIntent) }
        }
    }
}

@Composable
private fun TaskCard(task: SpeakingTask, onIntent: (SpeakingIntent) -> Unit) {
    val c = Examelon.colors
    val info = task.info()
    ExCard(Modifier.clickable(role = Role.Button, onClick = { onIntent(SpeakingIntent.ChooseTask(task)) }), spacing = Space.s2) {
        Text(info.title, style = Examelon.type.heading3, color = c.ink)
        Text(info.description, style = Examelon.type.body, color = c.inkMuted)
        PreparesFor(examLabels(info.exams))
    }
}

@Composable
private fun Practice(state: SpeakingState, onIntent: (SpeakingIntent) -> Unit) {
    val c = Examelon.colors
    val prompt = state.prompt ?: return
    val step = state.step
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s6)) {
        if (step != SpeakingStep.RESULT) PromptCard(prompt, hideText = prompt.task.hidesTextWhileAnswering && (step == SpeakingStep.RECORDING || step == SpeakingStep.SCORING))
        when (step) {
            SpeakingStep.READY -> {
                if (prompt.task.recordsDirectly) {
                    RecordButtonRow(RecordState.Ready, state, prompt) { onIntent(SpeakingIntent.Begin) }
                } else {
                    PrimaryButton(if (prompt.prepSeconds > 0) "Start preparing" else "Start recording", { onIntent(SpeakingIntent.Begin) })
                }
                Text(timingLine(prompt), style = Examelon.type.caption, color = c.inkMuted)
            }
            SpeakingStep.PREPARING -> {
                ExCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(if (prompt.task.hidesTextWhileAnswering) "Read and remember" else "Prepare your answer", style = Examelon.type.heading3, color = c.ink)
                    Text(formatTime(state.prepRemainingMs), style = Examelon.type.scoreXl, color = c.brand)
                    Text(if (prompt.task.hidesTextWhileAnswering) "The text disappears and recording starts when the time is up." else "Recording starts by itself when the time is up.", style = Examelon.type.caption, color = c.inkMuted)
                }
                PrimaryButton("Record now", { onIntent(SpeakingIntent.SkipPreparation) })
            }
            SpeakingStep.RECORDING, SpeakingStep.SCORING -> {
                RecordButtonRow(if (step == SpeakingStep.SCORING) RecordState.Checking else RecordState.Recording, state, prompt) { onIntent(SpeakingIntent.StopRecording) }
                if (step == SpeakingStep.SCORING) Text("Analyzing your answer. This can take a little while for a long answer.", style = Examelon.type.caption, color = c.inkMuted)
            }
            else -> {}
        }
        state.message?.let { Message(it) }
        state.feedback?.let { Feedback(it) }
        if (step == SpeakingStep.RESULT) {
            PrimaryButton("Next prompt", { onIntent(SpeakingIntent.Next) })
            ExButton("Record this one again", { onIntent(SpeakingIntent.TryAgain) })
        } else if (step == SpeakingStep.READY || step == SpeakingStep.PREPARING) {
            ExButton("Skip this prompt", { onIntent(SpeakingIntent.Next) })
        }
    }
}

@Composable
private fun RecordButtonRow(recordState: RecordState, state: SpeakingState, prompt: SpeakingPrompt, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        RecordButton(
            state = recordState,
            onClick = onClick,
            elapsed = formatTime(state.elapsedMs),
            allowed = formatTime(prompt.responseSeconds * 1000),
            enabled = recordState != RecordState.Checking,
        )
    }
}

private fun timingLine(prompt: SpeakingPrompt): String {
    val answer = formatTime(prompt.responseSeconds * 1000)
    return when {
        prompt.task.hidesTextWhileAnswering -> "${prompt.prepSeconds} seconds to read, then the text disappears and you have up to $answer to retell it."
        prompt.prepSeconds > 0 -> "${prompt.prepSeconds} seconds to prepare, then up to $answer to answer."
        else -> "You have up to $answer."
    }
}

@Composable
private fun PromptCard(prompt: SpeakingPrompt, hideText: Boolean) {
    val c = Examelon.colors
    ExCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalAlignment = Alignment.CenterVertically) {
            Text(prompt.task.info().instruction, style = Examelon.type.label, color = c.inkMuted, modifier = Modifier.weight(1f))
            ExamTag(prompt.level)
        }
        when {
            hideText -> Text("Tell it in your own words, with as many details as you remember.", style = Examelon.type.body, color = c.inkMuted)
            prompt.task == SpeakingTask.SENTENCE_BUILD -> Text(prompt.parts().joinToString("   /   "), style = Examelon.type.heading3, color = c.ink)
            else -> Text(prompt.text, style = Examelon.type.heading3, color = c.ink)
        }
        PreparesFor(examLabels(prompt.exams))
    }
}

@Composable
private fun Feedback(f: SpeakingFeedback) {
    val c = Examelon.colors
    ExCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, padding = Space.s5) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            if (f.correct != null) {
                Text(if (f.correct == true) "Correct" else "Not quite", style = Examelon.type.scoreXl, color = if (f.correct == true) c.success else c.danger)
                Box(Modifier.weight(1f))
            } else {
                Text("${f.overall}", style = Examelon.type.scoreXl, color = c.skillSpeaking)
                Text("/ 100", style = Examelon.type.body, color = c.inkSubtle, modifier = Modifier.padding(bottom = Space.s2))
                Box(Modifier.weight(1f))
                ExamTag("Estimated ${f.level}")
            }
        }
        f.criteria.forEach { criterion ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(criterion.label, style = Examelon.type.bodyStrong, color = c.ink)
                    Text("${criterion.score}", style = Examelon.type.bodyStrong, color = c.ink)
                }
                ProgressTrack(criterion.score / 100f, c.skillSpeaking, criterion.label, criterion.score, 100)
                Text(criterion.note, style = Examelon.type.caption, color = c.inkMuted)
            }
        }
        if (f.words.isNotEmpty()) WordChips(f.words)
        AnswerKey(f)
        Text(
            if (f.transcript.isBlank()) "We didn't hear any words." else "We heard: “${f.transcript}”",
            style = Examelon.type.body, color = c.inkMuted,
        )
        if (f.extraWords > 0) Text("${f.extraWords} extra ${if (f.extraWords == 1) "word" else "words"} not in the text.", style = Examelon.type.caption, color = c.inkSubtle)
        Text("${f.wordCount} words, ${f.wordsPerMinute} per minute, ${f.stats.pauseCount} long ${if (f.stats.pauseCount == 1) "pause" else "pauses"}.", style = Examelon.type.caption, color = c.inkSubtle)
        f.limits.forEach { Text(it, style = Examelon.type.caption, color = c.inkSubtle) }
    }
}

/** What was expected, shown only now that the learner has answered. */
@Composable
private fun AnswerKey(f: SpeakingFeedback) {
    if (f.answerKey.isEmpty()) return
    val c = Examelon.colors
    val heading = when (f.task) {
        SpeakingTask.SHORT_ANSWER, SpeakingTask.OPPOSITE -> if (f.answerKey.size == 1) "Accepted answer" else "Accepted answers"
        SpeakingTask.SENTENCE_BUILD -> "The sentence"
        SpeakingTask.RETELL -> "Ideas you did not mention"
        else -> return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
        Text(heading, style = Examelon.type.label, color = c.inkMuted)
        f.answerKey.forEach { Text(it, style = Examelon.type.body, color = c.ink) }
    }
}
