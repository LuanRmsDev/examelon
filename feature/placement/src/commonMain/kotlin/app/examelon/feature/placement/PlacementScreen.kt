package app.examelon.feature.placement

import app.examelon.core.audio.AudioRecorder
import app.examelon.core.audio.rememberAudioPlayer
import app.examelon.core.audio.rememberAudioRecorder
import app.examelon.domain.listenrepeat.MAX_RECORDING_MS
import app.examelon.shared.api.PlacementResult
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import app.examelon.ui.components.WidePageWidth
import app.examelon.ui.components.RemoteImage
import app.examelon.ui.components.FeatureColumnWidth
import app.examelon.ui.components.ContextAnswer
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.LevelBadge
import app.examelon.ui.components.ListenButton
import app.examelon.ui.components.ListenState
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.Message
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.ProgressTrack
import app.examelon.ui.components.RecordButton
import app.examelon.ui.components.RecordState
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.ThemesSideBySide
import app.examelon.ui.components.cefrName
import app.examelon.ui.components.formatTime
import app.examelon.ui.components.skillKindOf
import app.examelon.ui.exercise.ItemActions
import app.examelon.ui.exercise.ItemBlock
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PlacementScreen(onBack: () -> Unit, onFinished: () -> Unit, onOpenReview: (String) -> Unit = {}) {
    val viewModel = koinViewModel<PlacementViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player = rememberAudioPlayer()
    val recorder = rememberAudioRecorder()
    DisposableEffect(player, recorder) { onDispose { player.stop(); recorder.cancel() } }
    PlacementContent(
        state, viewModel::onIntent, onBack, onFinished, onPlay = { player.play(it) },
        recorder = recorder, nowMs = { Clock.System.now().toEpochMilliseconds() }, onOpenReview = onOpenReview,
    )
}

@Composable
fun PlacementContent(
    state: PlacementState,
    onIntent: (PlacementIntent) -> Unit,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    onPlay: (String) -> Unit = {},
    recorder: AudioRecorder? = null,
    /** The clock the ViewModel's deadlines are in. */
    nowMs: () -> Long = { 0L },
    onOpenReview: (String) -> Unit = {},
) {
    var confirmLeave by remember { mutableStateOf(false) }
    // Leaving mid-test gives the attempt up (it was counted when it started), so ask first.
    val leave = { if (state.step == PlacementStep.PLAYING) confirmLeave = true else onBack() }
    when (state.step) {
        PlacementStep.STARTING -> {
            // Leaving is allowed while the test is being built: nothing of the learner's is lost yet.
            LoadingScreen(onBack)
            return
        }
        // The answers are on their way and must not be abandoned; a slow or failed send ends in the error below.
        PlacementStep.SUBMITTING -> {
            LoadingScreen(null)
            return
        }
        // The server's own words say which limit it is (the free plan's one test, or today's); there is nothing to retry.
        PlacementStep.LIMIT_REACHED -> {
            ErrorScreen(
                message = state.message ?: "Your free plan's placement test has been used.",
                title = "Your free test is used",
                onRetry = onBack,
                onBack = onBack,
                retryLabel = "Back",
            )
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
    // A state that should not happen (a test with no question on screen, a finished test with no result) is an error, never a blank page.
    if ((state.step == PlacementStep.PLAYING && state.current == null) || (state.step == PlacementStep.RESULT && state.result == null)) {
        ErrorScreen("The test could not be shown.", onRetry = { onIntent(PlacementIntent.Retry) }, onBack = onBack, title = "Something went wrong")
        return
    }
    FeatureScaffold(
        title = "Placement test",
        subtitle = if (state.step == PlacementStep.RESULT) "Your estimated level" else null,
        onBack = if (state.step == PlacementStep.RESULT) null else leave,
        maxWidth = if (state.step == PlacementStep.PLAYING) WidePageWidth else FeatureColumnWidth,
        headerTrailing = {
            if (state.step == PlacementStep.PLAYING) {
                Text("Question ${state.position + 1} of ${state.questions.size}", style = Examelon.type.label, color = Examelon.colors.inkMuted)
            }
        },
    ) {
        when (state.step) {
            PlacementStep.INTRO -> Intro { onIntent(PlacementIntent.Start) }
            PlacementStep.PLAYING -> Playing(state, onIntent, onPlay, recorder, nowMs)
            PlacementStep.RESULT -> state.result?.let { Result(it, onFinished, onOpenReview) }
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
            "Six skills, each a little harder as you go: grammar, vocabulary, reading, listening, and your fluency and pronunciation " +
                "(you listen to a sentence and say it back). There are at most 50 questions and it takes about 30 minutes.",
            style = Examelon.type.body, color = c.inkMuted,
        )
        Text("• Answer a question to go on to the next. Every question has its own time, and when it runs out the test moves on. You cannot go back.", style = Examelon.type.body, color = c.inkMuted)
        Text("• Find a quiet place, and use headphones for the listening part. Speaking uses your microphone.", style = Examelon.type.body, color = c.inkMuted)
        Text("• It counts as your free test for today from the moment you start.", style = Examelon.type.body, color = c.inkMuted)
        Text("• Afterwards you can go through every question and see what was right and wrong. Writing is not part of this test yet.", style = Examelon.type.body, color = c.inkMuted)
        Text("The result is an estimate, not an official score.", style = Examelon.type.caption, color = c.inkMuted)
        PrimaryButton("Start the test", onStart, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Playing(state: PlacementState, onIntent: (PlacementIntent) -> Unit, onPlay: (String) -> Unit, recorder: AudioRecorder?, nowMs: () -> Long) {
    val q = state.current ?: return
    val session = state.session ?: return
    val c = Examelon.colors
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onIntent)
    var recording by remember(state.position) { mutableStateOf(false) }
    var recordedMs by remember(state.position) { mutableStateOf(0) }
    var micMessage by remember(state.position) { mutableStateOf<String?>(null) }
    var remainingMs by remember(state.position) { mutableStateOf(if (state.deadlineMs > 0) (state.deadlineMs - nowMs()).coerceAtLeast(0) else q.seconds * 1000L) }
    val stopAndSend: suspend () -> Unit = {
        if (recording && q is SpeakingQuestion) {
            recording = false
            recorder?.stop()?.let { latest(PlacementIntent.Speak(q.clip.index, it)) }
        }
    }
    // The question's own time. Its end is a moment (kept by the ViewModel), so a rotation or a resize does not give more time.
    LaunchedEffect(state.position, state.deadlineMs) {
        if (state.deadlineMs <= 0) return@LaunchedEffect
        while (true) {
            remainingMs = (state.deadlineMs - nowMs()).coerceAtLeast(0)
            if (remainingMs <= 0) break
            delay(250)
        }
        stopAndSend()
        latest(PlacementIntent.TimeUp)
    }
    LaunchedEffect(recording) {
        while (recording) {
            delay(100)
            recordedMs += 100
            if (recordedMs >= MAX_RECORDING_MS) stopAndSend()
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        skillKindOf(q.skill)?.let { SkillChip(it) }
        TimeLeft(((remainingMs + 999) / 1000).toInt())
    }
    ProgressTrack((state.position + 1f) / state.questions.size, c.brand, "Progress", state.position + 1, state.questions.size)
    when (q) {
        is ExerciseQuestion -> {
            val part = session.parts[q.part]
            if (part.set.instructions.isNotBlank()) Text(part.set.instructions, style = Examelon.type.caption, color = c.inkMuted)
            // What to read or look at beside what to answer; on a wide window they are two columns.
            val hasContext = part.set.passage != null || q.item.imageUrl != null
            val context: @Composable ColumnScope.() -> Unit = {
                part.set.passage?.let { ExCard { Text(it, style = Examelon.type.body, color = c.ink) } }
                q.item.imageUrl?.let { RemoteImage(it, q.item.imageAlt.orEmpty()) }
            }
            ContextAnswer(if (hasContext) context else null) {
                ItemBlock(
                    q.item.copy(imageUrl = null), state.answers[q.key].orEmpty(),
                    actions = ItemActions(
                        choose = { item, id -> onIntent(PlacementIntent.Choose(q.part, item, id)) },
                        setSlot = { item, slot, text -> onIntent(PlacementIntent.SetSlot(q.part, item, slot, text)) },
                        addPiece = { item, id -> onIntent(PlacementIntent.AddPiece(q.part, item, id)) },
                        removePiece = { item, id -> onIntent(PlacementIntent.RemovePiece(q.part, item, id)) },
                    ),
                    onPlay = onPlay,
                )
            }
        }
        is SpeakingQuestion -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 640.dp)) {
                SpeakingBlock(
                    q, state.speak[q.clip.index], micMessage ?: state.speakMessage.takeIf { state.speak[q.clip.index] == SpeakStatus.FAILED }, recording, recordedMs, onPlay,
                    onRecord = {
                        scope.launch {
                            if (recording) stopAndSend()
                            else if (recorder?.start() == true) { recordedMs = 0; micMessage = null; recording = true }
                            else micMessage = "We could not use the microphone. Allow it in your settings, then try again."
                        }
                    },
                )
            }
        }
    }
    if (state.isLast && state.unanswered > 0) {
        Text("You left ${state.unanswered} ${if (state.unanswered == 1) "question" else "questions"} blank.", style = Examelon.type.caption, color = c.inkMuted)
    }
    // Going on needs an answer; only the timer moves a test on without one.
    if (!state.canContinue) Text(
        if (q is SpeakingQuestion) "Record your answer to go on. If the time runs out, the test moves on." else "Answer to go on. If the time runs out, the test moves on.",
        style = Examelon.type.caption, color = c.inkMuted,
    )
    // On a wide window the button keeps a reasonable width at the end of the row, as in the mock test.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        val go = Modifier.widthIn(max = 420.dp).fillMaxWidth()
        if (state.isLast) PrimaryButton("Finish the test", { scope.launch { onIntent(PlacementIntent.Submit) } }, go, enabled = state.canContinue)
        else PrimaryButton("Next", { scope.launch { onIntent(PlacementIntent.Next) } }, go, enabled = state.canContinue)
    }
}

/** Listen to the sentence, then say it back. The sentence is not written here: it is in the review afterwards. */
@Composable
private fun SpeakingBlock(q: SpeakingQuestion, status: SpeakStatus?, message: String?, recording: Boolean, recordedMs: Int, onPlay: (String) -> Unit, onRecord: () -> Unit) {
    val c = Examelon.colors
    var listened by remember(q.clip.index) { mutableStateOf(false) }
    Text("Listen to the sentence, then say it back clearly and in one smooth go.", style = Examelon.type.bodyStrong, color = c.ink)
    ExCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            ListenButton(if (listened) ListenState.Done else ListenState.Ready, { listened = true; onPlay(q.clip.audioUrl) }, enabled = !recording && status != SpeakStatus.SENDING)
            RecordButton(
                state = when {
                    status == SpeakStatus.SENDING -> RecordState.Checking
                    recording -> RecordState.Recording
                    status == SpeakStatus.SENT -> RecordState.Done
                    else -> RecordState.Ready
                },
                onClick = onRecord,
                elapsed = formatTime(recordedMs), allowed = formatTime(MAX_RECORDING_MS),
                enabled = status != SpeakStatus.SENDING && status != SpeakStatus.SENT,
                caption = if (status == SpeakStatus.SENT) "Recorded" else null,
            )
        }
    }
    if (status == SpeakStatus.SENT) Text("Your answer is saved. Go on to the next question.", style = Examelon.type.caption, color = c.inkMuted)
    message?.let { Message(it) }
}

@Composable
private fun Result(out: PlacementResult, onFinished: () -> Unit, onOpenReview: (String) -> Unit) {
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
                "Writing is not part of it yet.",
            style = Examelon.type.caption, color = c.inkMuted,
        )
        if (out.result.hasReview) PrimaryButton("See what was right and wrong", { onOpenReview(out.result.id) }, Modifier.fillMaxWidth())
        if (out.result.hasReview) ExButton("Done", onFinished, Modifier.fillMaxWidth()) else PrimaryButton("Done", onFinished, Modifier.fillMaxWidth())
    }
}

/**
 * The question's time as a large pill. It starts green, turns amber for the last 20 seconds and red for the last 10, so a glance
 * says how much is left without reading the number.
 */
@Composable
private fun TimeLeft(seconds: Int) {
    val c = Examelon.colors
    val (background, text) = when {
        seconds <= 10 -> c.dangerSoft to c.danger
        seconds <= 20 -> c.warningSoft to c.warning
        else -> c.brandSoft to c.onBrandSoft
    }
    Row(
        Modifier.background(background, RoundedCornerShape(Radius.md)).padding(horizontal = Space.s3, vertical = Space.s1)
            .semantics { contentDescription = "$seconds seconds left" },
        horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Time left", style = Examelon.type.label, color = text)
        Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = Examelon.type.scoreM, color = text)
    }
}

@Preview
@Composable
private fun TimeLeftPreview() = ThemesSideBySide {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) { listOf(45, 18, 7).forEach { TimeLeft(it) } }
}
