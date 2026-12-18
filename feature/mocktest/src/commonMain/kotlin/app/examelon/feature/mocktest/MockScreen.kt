package app.examelon.feature.mocktest

import app.examelon.ui.components.DialogText
import app.examelon.core.audio.AudioRecorder
import app.examelon.core.audio.rememberAudioPlayer
import app.examelon.core.audio.rememberAudioRecorder
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.MockResult
import app.examelon.shared.api.MockScore
import app.examelon.shared.api.MockSectionInfo
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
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
import app.examelon.ui.components.PageWidth
import app.examelon.ui.components.RemoteImage
import app.examelon.ui.components.SplitPage
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The longest recording the server takes in a mock test (about two minutes of 16 kHz mono); an exam answer is never given more than this. */
private const val MAX_ANSWER_MS = 120_000

@Composable
fun MockScreen(exam: String, onBack: () -> Unit, onFinished: () -> Unit, onOpenReview: (String) -> Unit = {}, onHome: () -> Unit = onBack, browserBack: Int = 0) {
    val viewModel = koinViewModel<MockViewModel>(key = exam) { parametersOf(exam) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player = rememberAudioPlayer()
    val recorder = rememberAudioRecorder()
    DisposableEffect(player, recorder) { onDispose { player.stop(); recorder.cancel() } }
    // A recording never carries over to another section or screen. Questions of one listening part share a recording, so going
    // to the next question of the same part must not cut it off: it stops only when the question has a different recording.
    val recordingUrl = (state.current as? ItemQuestion)?.let(::playKey)
    val speakingKey = if (state.current is SpeakQuestion) state.position else -1
    LaunchedEffect(state.step, state.section, state.stage?.stage, recordingUrl, speakingKey) { player.stop() }
    MockContent(
        state, viewModel::onIntent, onBack, onFinished,
        onPlay = { url, from, to -> if (from != null && to != null && to > from) player.playRange(url, from, to) else player.play(url) },
        recorder = recorder, nowMs = { Clock.System.now().toEpochMilliseconds() }, onOpenReview = onOpenReview, onHome = onHome, browserBack = browserBack)
}

@Composable
fun MockContent(
    state: MockState,
    onIntent: (MockIntent) -> Unit,
    onBack: () -> Unit,
    onFinished: () -> Unit,
    /** Plays a recording: the whole of it, or only the stretch between the two times (milliseconds) when they are given. */
    onPlay: (url: String, fromMs: Int?, toMs: Int?) -> Unit = { _, _, _ -> },
    recorder: AudioRecorder? = null,
    /** The clock the ViewModel's deadline is in. */
    nowMs: () -> Long = { 0L },
    onOpenReview: (String) -> Unit = {},
    /** Where "leave the test" goes: Home. Before the test has started, Back goes one step back instead. */
    onHome: () -> Unit = onBack,
    /** Counts presses of the browser's Back button (web); each one asks to leave, like the screen's own Back. */
    browserBack: Int = 0,
) {
    var confirmLeave by remember { mutableStateOf(false) }
    // Once the test has started it was counted, so leaving gives it up: ask first.
    val started = state.session != null && state.step != MockStep.RESULT && state.step != MockStep.LIMIT_REACHED
    val leave = { if (started) confirmLeave = true else onBack() }
    LaunchedEffect(browserBack) {
        if (browserBack == 0) return@LaunchedEffect
        when (state.step) {
            MockStep.SUBMITTING, MockStep.FINISHING -> Unit // no way out while the answers are being sent
            MockStep.RESULT -> onBack()
            else -> leave()
        }
    }
    // Shown on every screen that offers a way out, including the ones that replace the whole page.
    val leaveDialog: @Composable () -> Unit = {
        if (confirmLeave) {
            AlertDialog(
                onDismissRequest = { confirmLeave = false },
                title = { Text("Leave the test?") },
                text = { DialogText("Your answers will be lost. The test was counted when you started it, and a section's clock does not stop.") },
                confirmButton = { TextButton({ confirmLeave = false; onHome() }) { Text("Leave") } },
                dismissButton = { TextButton({ confirmLeave = false }) { Text("Keep going") } },
            )
        }
    }
    when (state.step) {
        // A section that never opens must not trap the learner: the way out is always there (asking first once the test was counted).
        MockStep.LOADING, MockStep.STARTING, MockStep.OPENING -> { LoadingScreen(leave); leaveDialog(); return }
        // The answers are on their way and must not be abandoned; a slow or failed send ends in the error below.
        MockStep.SUBMITTING, MockStep.FINISHING -> { LoadingScreen(null); return }
        MockStep.LIMIT_REACHED -> {
            ErrorScreen(state.message ?: "Today's free test is used.", title = "Your free test is used", onRetry = onBack, onBack = onBack, retryLabel = "Back")
            return
        }
        MockStep.LOAD_FAILED, MockStep.START_FAILED -> {
            ErrorScreen(state.message ?: "The test could not start.", title = "We couldn't start the test", onRetry = { onIntent(MockIntent.Retry) }, onBack = onBack)
            return
        }
        MockStep.OPEN_FAILED -> {
            ErrorScreen(
                state.message ?: "The section could not start.", title = "We couldn't open this section", onRetry = { onIntent(MockIntent.Retry) }, onBack = leave,
                secondaryLabel = "Skip this section", onSecondary = { onIntent(MockIntent.SkipSection) },
            )
            leaveDialog()
            return
        }
        MockStep.SUBMIT_FAILED -> {
            ErrorScreen(
                state.message ?: "Your answers could not be sent.", title = "We couldn't send your answers", onRetry = { onIntent(MockIntent.Retry) }, onBack = leave,
                secondaryLabel = "Go on without them", onSecondary = { onIntent(MockIntent.SkipSection) },
            )
            leaveDialog()
            return
        }
        MockStep.FINISH_FAILED -> {
            ErrorScreen(
                state.message ?: "The result could not be worked out.", title = "We couldn't finish the test", onRetry = { onIntent(MockIntent.Retry) }, onBack = leave,
                secondaryLabel = "Back to Home", onSecondary = leave,
            )
            leaveDialog()
            return
        }
        else -> Unit
    }
    if ((state.step == MockStep.PLAYING && state.current == null) || (state.step == MockStep.RESULT && state.result == null) || (state.step == MockStep.INTRO && state.exam == null)) {
        ErrorScreen("The test could not be shown.", onRetry = { onIntent(MockIntent.Load) }, onBack = onBack, title = "Something went wrong")
        return
    }
    FeatureScaffold(
        maxWidth = if (state.step == MockStep.PLAYING) PageWidth.Wide else PageWidth.Reading,
        title = state.exam?.title ?: state.session?.title ?: "Mock test",
        subtitle = when (state.step) {
            MockStep.RESULT -> "Your estimated score"
            MockStep.PLAYING, MockStep.SECTION_INTRO -> "Section ${state.section + 1} of ${state.sections.size}"
            else -> null
        },
        onBack = if (state.step == MockStep.RESULT) null else leave,
        // Each question, section page and the result open at the top, not where the last one was scrolled to.
        scrollKey = listOf(state.step, state.section, state.stage?.stage, state.position),
        headerTrailing = {
            if (state.step == MockStep.PLAYING) Text("Question ${state.position + 1} of ${state.questions.size}", style = Examelon.type.label, color = Examelon.colors.inkMuted)
        },
    ) {
        when (state.step) {
            MockStep.INTRO -> Intro(state, onIntent)
            MockStep.SECTION_INTRO -> state.info?.let { SectionIntro(it, state.section, state.sections.size) { onIntent(MockIntent.BeginSection) } }
            MockStep.PLAYING -> Playing(state, onIntent, onPlay, recorder, nowMs)
            MockStep.RESULT -> state.result?.let { Result(it, onFinished, onOpenReview) }
            else -> Unit
        }
    }
    leaveDialog()
}

private fun minutes(seconds: Int) = if (seconds % 60 == 0) "${seconds / 60} min" else "${seconds / 60} min ${seconds % 60} s"

@Composable
private fun Intro(state: MockState, onIntent: (MockIntent) -> Unit) {
    val c = Examelon.colors
    val exam = state.exam ?: return
    ExCard(padding = Space.s5) {
        Text("A full ${exam.title} practice test", style = Examelon.type.heading2, color = c.ink)
        Text(
            "It follows the exam's format as closely as we can: its sections, question types and time limits. " +
                "Plan for about ${exam.totalSeconds / 60} minutes without a break.",
            style = Examelon.type.body, color = c.inkMuted,
        )
        exam.sections.forEach { s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(s.label, style = Examelon.type.bodyStrong, color = c.ink)
                Text("${minutes(s.seconds)} · ${s.items} questions", style = Examelon.type.caption, color = c.inkMuted)
            }
        }
        Text("• Each section has its own clock. When it runs out, the section ends and what you answered is sent. You cannot go back.", style = Examelon.type.body, color = c.inkMuted)
        val sectionSkills = exam.sections.map { it.skill }
        val tips = buildList {
            add("Find a quiet place")
            if ("listening" in sectionSkills || "speaking" in sectionSkills) add("use headphones")
        }.joinToString(" and ") + "."
        Text(
            "• $tips" + exam.sections.firstOrNull { it.skill == "listening" }?.let { l -> l.audioPlays?.let { if (l.playsVary) " How many times a listening recording plays depends on the question." else " Listening recordings play ${times(it)}." } }.orEmpty() + (if ("speaking" in sectionSkills) " Speaking uses your microphone." else ""),
            style = Examelon.type.body, color = c.inkMuted,
        )
        Text("• It counts as your free test for today from the moment you start. Afterwards you can go through every question.", style = Examelon.type.body, color = c.inkMuted)
        // What a learner should know before relying on the result: where this test is not the real exam.
        Text("How it differs from the real exam", style = Examelon.type.bodyStrong, color = c.ink)
        (exam.differences + "It is not supervised: there is no test centre, ID check or proctor.").forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text("\u2022", style = Examelon.type.body, color = c.inkMuted)
                Text(line, Modifier.weight(1f), style = Examelon.type.body, color = c.inkMuted)
            }
        }
        Text("The result is an Examelon estimate, shown as a range, not an official score.", style = Examelon.type.caption, color = c.inkMuted)
        if (!exam.available) Message(exam.note ?: "This test is not available yet.")
        PrimaryButton("Start the test", { onIntent(MockIntent.Start) }, Modifier.fillMaxWidth(), enabled = exam.available)
    }
}

@Composable
private fun SectionIntro(info: MockSectionInfo, index: Int, total: Int, onBegin: () -> Unit) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        Text(info.label, style = Examelon.type.heading2, color = c.ink)
        Text("${minutes(info.seconds)} · ${info.items} questions", style = Examelon.type.bodyStrong, color = c.ink)
        if (info.tasks.isNotEmpty()) Text("Task types: ${info.tasks.joinToString(", ")}.", style = Examelon.type.body, color = c.inkMuted)
        Text("• The ${minutes(info.seconds)} start when you press the button, and they keep running.", style = Examelon.type.body, color = c.inkMuted)
        if (!info.canGoBack) Text("• You cannot go back to an earlier question.", style = Examelon.type.body, color = c.inkMuted)
        info.audioPlays?.let {
            val plays = if (info.playsVary) "How many times a recording plays depends on the question; the note under the play button says how often." else "Each recording plays ${times(it)}."
            Text("• $plays Press play when you are ready.", style = Examelon.type.body, color = c.inkMuted)
        }
        if (info.timedQuestions) Text("• Some questions have their own time, shown above them. When it runs out, the test goes on to the next one.", style = Examelon.type.body, color = c.inkMuted)
        if (info.adaptive) Text("• The section has two parts. How you do in the first decides how hard the second is.", style = Examelon.type.body, color = c.inkMuted)
        if (info.skill == "speaking") Text("• Allow the microphone. Record each answer, then go on. Speak clearly and at a natural pace.", style = Examelon.type.body, color = c.inkMuted)
        Text("Section ${index + 1} of $total", style = Examelon.type.caption, color = c.inkMuted)
        PrimaryButton(if (index == 0) "Start the section" else "Start the next section", onBegin, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Playing(state: MockState, onIntent: (MockIntent) -> Unit, onPlay: (String, Int?, Int?) -> Unit, recorder: AudioRecorder?, nowMs: () -> Long) {
    val q = state.current ?: return
    val stage = state.stage ?: return
    val c = Examelon.colors
    val latest by rememberUpdatedState(onIntent)
    val scope = rememberCoroutineScope()
    var recording by remember(state.position, state.stage) { mutableStateOf(false) }
    var recordedMs by remember(state.position, state.stage) { mutableStateOf(0) }
    var micMessage by remember(state.position, state.stage) { mutableStateOf<String?>(null) }
    var remainingMs by remember(state.stage) { mutableStateOf(if (state.deadlineMs > 0) (state.deadlineMs - nowMs()).coerceAtLeast(0) else stage.secondsLeft * 1000L) }
    var asked by remember(state.position, state.stage) { mutableStateOf(false) }
    var questionLeftMs by remember(state.position, state.stage) { mutableStateOf(0L) }
    var prepLeftMs by remember(state.position, state.stage) { mutableStateOf(((q as? SpeakQuestion)?.item?.prepSeconds ?: 0) * 1000L) }
    // A question that is a recording (a lecture, a spoken question): the time to get ready starts when it has finished playing.
    val listenFirst = (q as? SpeakQuestion)?.item?.kind == LISTEN
    var heardAtMs by remember(state.position, state.stage) { mutableStateOf(0L) }
    val limitMs = if (q is SpeakQuestion) minOf(q.item.seconds * 1000, MAX_ANSWER_MS) else 0
    val sendRecording: suspend () -> Unit = {
        if (recording && q is SpeakQuestion) {
            recording = false
            recorder?.stop()?.let { latest(MockIntent.Speak(q.item.index, it)) }
        }
    }
    val startRecording: suspend () -> Unit = {
        prepLeftMs = 0
        if (recorder?.start() == true) { recordedMs = 0; micMessage = null; recording = true }
        else micMessage = "We could not use the microphone. Allow it in your settings, then try again."
    }
    // The question's own clock (and its block's), on top of the section's: when it runs out, the app moves on, as in the exam.
    LaunchedEffect(state.position, state.stage, state.questionDeadlineMs) {
        val ends = state.questionDeadlineMs
        if (ends <= 0) { questionLeftMs = 0; return@LaunchedEffect }
        while (true) {
            questionLeftMs = (ends - nowMs()).coerceAtLeast(0)
            if (questionLeftMs <= 0) break
            delay(250)
        }
        latest(MockIntent.QuestionTimeUp(state.position))
    }
    // Time to get ready before a spoken answer; recording starts by itself when it is over, as in the exam.
    LaunchedEffect(state.position, state.stage, heardAtMs) {
        if (q !is SpeakQuestion || state.speak[q.item.index] != null) return@LaunchedEffect
        if (listenFirst) {
            if (heardAtMs <= 0) return@LaunchedEffect
            delay((heardAtMs - nowMs()).coerceAtLeast(0))
        } else if (prepLeftMs <= 0) return@LaunchedEffect
        while (prepLeftMs > 0) {
            delay(250)
            prepLeftMs = (prepLeftMs - 250).coerceAtLeast(0)
        }
        if (!recording && state.speak[q.item.index] == null) startRecording()
    }
    // The section's clock. Its end is a moment (kept by the ViewModel), so a rotation or a resize does not give more time.
    LaunchedEffect(state.stage, state.deadlineMs) {
        if (state.deadlineMs <= 0) return@LaunchedEffect
        while (true) {
            remainingMs = (state.deadlineMs - nowMs()).coerceAtLeast(0)
            if (remainingMs <= 0) break
            delay(250)
        }
        sendRecording()
        latest(MockIntent.TimeUp)
    }
    LaunchedEffect(recording) {
        while (recording) {
            delay(100)
            recordedMs += 100
            if (recordedMs >= limitMs) sendRecording()
        }
    }
    // Context: the clock and what to read, see or know. Answer: what to answer and the button to go on.
    val about: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            skillKindOf(state.info?.skill.orEmpty())?.let { SkillChip(it) }
            TimeLeft(((remainingMs + 999) / 1000).toInt())
        }
        if (state.questionDeadlineMs > 0) {
            val secs = ((questionLeftMs + 999) / 1000).toInt()
            Text(
                "Time for this ${if (state.questionDeadlineMs == state.itemDeadlineMs) "question" else "part"}: ${secs / 60}:${(secs % 60).toString().padStart(2, '0')}",
                style = Examelon.type.bodyStrong, color = if (secs <= 10) c.danger else c.ink,
            )
        }
        ProgressTrack((state.position + 1f) / state.questions.size, c.brand, "Progress", state.position + 1, state.questions.size)
        if (stage.stages > 1) Text("Part ${stage.stage} of ${stage.stages}", style = Examelon.type.label, color = c.inkMuted)
    }
    val itemPart = (q as? ItemQuestion)?.let { stage.parts[it.part] }
    val left: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            about()
            if (q is ItemQuestion && itemPart != null) {
                if (q.task.isNotBlank()) Text(q.task, style = Examelon.type.heading3, color = c.ink)
                if (itemPart.set.instructions.isNotBlank()) Text(itemPart.set.instructions, style = Examelon.type.body, color = c.inkMuted)
                // A highlight question shows the passage on the right, as the words to select.
                if (q.item.engine != ExerciseEngine.HIGHLIGHT) itemPart.set.passage?.let { ExCard { Text(it, style = Examelon.type.body, color = c.ink) } }
                q.item.imageUrl?.let { RemoteImage(it, q.item.imageAlt.orEmpty()) }
            }
        }
    }
    val right: @Composable ColumnScope.() -> Unit = {
        when (q) {
            is ItemQuestion -> {
                val actions = ItemActions(
                    choose = { item, id -> onIntent(MockIntent.Choose(q.part, item, id)) },
                    setSlot = { item, slot, text -> onIntent(MockIntent.SetSlot(q.part, item, slot, text)) },
                    addPiece = { item, id -> onIntent(MockIntent.AddPiece(q.part, item, id)) },
                    removePiece = { item, id -> onIntent(MockIntent.RemovePiece(q.part, item, id)) },
                )
                // The recording is played by this button, as many times as the exam allows; the item itself carries no play button.
                q.item.audioUrl?.let { url ->
                    Plays(state.playsLeft(q), state.playsAllowed(q)) {
                        playKey(q)?.let { onIntent(MockIntent.Played(it)) }
                        onPlay(url, q.item.audioStartMs, q.item.audioEndMs)
                    }
                }
                val marked = state.checked[q.key]
                ItemBlock(
                    q.item.copy(audioUrl = null, imageUrl = null), state.answers[q.key].orEmpty(), actions = actions, onPlay = {},
                    passage = itemPart?.set?.passage, marked = marked?.correctOptions,
                )
                if (state.marksAsItGoes(q)) {
                    when {
                        // A result, not a problem to fix: the options already carry "Correct" and "Your answer".
                        marked != null -> Text(
                            if (marked.correct) "Right." else "Not quite. The right answer is marked.",
                            style = Examelon.type.bodyStrong, color = if (marked.correct) c.success else c.ink,
                        )
                        q.key in state.checking -> Text("Checking your answer…", style = Examelon.type.caption, color = c.inkMuted)
                        else -> Text("Your choice is marked as soon as you make it, and it cannot be changed.", style = Examelon.type.caption, color = c.inkMuted)
                    }
                    state.checkMessage?.let { Message(it) }
                }
            }
            is SpeakQuestion -> SpeakingBlock(
                q, state.speak[q.item.index], micMessage ?: state.speakMessage.takeIf { state.speak[q.item.index] == SpeakStatus.FAILED }, recording, recordedMs, limitMs,
                played = q.item.audioUrl?.let { state.playsLeft(q) == 0 } ?: false,
                prepLeftMs = prepLeftMs,
                listening = listenFirst && heardAtMs > 0 && prepLeftMs == q.item.prepSeconds * 1000L && !recording && state.speak[q.item.index] == null,
                onPlay = { url ->
                    onIntent(MockIntent.Played(url)); onPlay(url, null, null)
                    if (listenFirst) heardAtMs = nowMs() + q.item.durationMs
                },
                onRecord = { scope.launch { if (recording) sendRecording() else startRecording() } },
            )
        }
        if (state.isLastQuestion && state.unanswered > 0) {
            Text("You left ${state.unanswered} ${if (state.unanswered == 1) "question" else "questions"} blank.", style = Examelon.type.caption, color = c.inkMuted)
        }
        if (!state.isLastQuestion) {
            // Going on needs an answer: a choice or text for a question, a recording the server has finished processing for speaking.
            if (state.isAnswered(q)) PrimaryButton("Next", { onIntent(MockIntent.Next) }, Modifier.fillMaxWidth(), enabled = !recording)
        } else {
            val label = when {
                stage.stage < stage.stages -> "Go on to part ${stage.stage + 1}"
                state.isLastSection -> "Finish the test"
                else -> "Finish this section"
            }
            PrimaryButton(label, { asked = true }, Modifier.fillMaxWidth(), enabled = !recording && !state.sending)
            if (state.sending) Text("Your last answer is still being processed. You can finish in a moment.", style = Examelon.type.caption, color = c.inkMuted)
        }
    }
    // Two columns only when there is something to read or look at beside the answer (SplitPage's rules).
    val material = q is ItemQuestion && (q.item.imageUrl != null || (q.item.engine != ExerciseEngine.HIGHLIGHT && itemPart?.set?.passage != null))
    SplitPage(left = left, material = material, right = right)
    if (asked) {
        AlertDialog(
            onDismissRequest = { asked = false },
            title = { Text("Send your answers?") },
            text = { DialogText("You cannot come back to this ${if (stage.stage < stage.stages) "part" else "section"} afterwards.") },
            confirmButton = { TextButton({ asked = false; onIntent(MockIntent.FinishStage) }) { Text("Send") } },
            dismissButton = { TextButton({ asked = false }) { Text("Not yet") } },
        )
    }
}

/** How many plays, in words: "once", "twice", "3 times". */
private fun times(n: Int) = when (n) { 1 -> "once"; 2 -> "twice"; else -> "$n times" }

/** A recording button that works as many times as the exam allows (once, twice, or as often as wanted): a press after that is not allowed, as in the exam. */
@Composable
private fun Plays(left: Int, allowed: Int, onClick: () -> Unit) {
    val note = when {
        allowed >= ExamTaskPlays.UNLIMITED -> "Play it as often as you like."
        left == 0 -> "You have heard this recording."
        allowed == 1 -> "You hear it once."
        left == allowed -> "You hear it ${times(allowed)}."
        else -> "You can hear it once more."
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s1)) {
        ListenButton(if (left == 0) ListenState.Done else ListenState.Ready, onClick, enabled = left > 0)
        Text(note, style = Examelon.type.caption, color = Examelon.colors.inkMuted)
    }
}

/** The kind of speaking question that is a recording to listen to first, then answer (a lecture to retell, a spoken question). */
private const val LISTEN = "listen"

/**
 * A sentence to repeat (listen once, say it back), an interview question (read it, answer it), a photo to describe, or a recording
 * to answer (listen once; getting ready and recording follow by themselves). [listening]: the recording is playing.
 */
@Composable
private fun SpeakingBlock(
    q: SpeakQuestion, status: SpeakStatus?, message: String?, recording: Boolean, recordedMs: Int, limitMs: Int, played: Boolean,
    prepLeftMs: Long, listening: Boolean, onPlay: (String) -> Unit, onRecord: () -> Unit,
) {
    val c = Examelon.colors
    val repeat = q.item.kind == "repeat"
    val listen = q.item.kind == LISTEN
    Text(
        q.item.instructions ?: when {
            repeat -> "Listen to the sentence, then say it back exactly as you heard it."
            listen -> q.item.prompt ?: "Listen to the recording, then answer. It plays once; recording starts by itself when it ends."
            q.item.kind == "photo" -> "Describe the image in as much detail as you can, for as long as the time allows."
            else -> "Answer the question. Speak for as long as the time allows."
        },
        style = Examelon.type.bodyStrong, color = c.ink,
    )
    q.item.imageUrl?.let { RemoteImage(it, q.item.imageAlt.orEmpty()) }
    if (!repeat && !listen) q.item.prompt?.let { ExCard { Text(it, style = Examelon.type.heading3, color = c.ink) } }
    if (listening) {
        val then = if (q.item.prepSeconds > 0) "you have ${q.item.prepSeconds} s to get ready, then your answer is recorded" else "your answer is recorded at once"
        Text("Listen. When it ends, $then.", style = Examelon.type.bodyStrong, color = c.ink)
    }
    else if (prepLeftMs > 0 && !recording && status == null && (!listen || played)) {
        val secs = ((prepLeftMs + 999) / 1000).toInt()
        Text("Get ready: recording starts by itself in $secs s. You can start sooner.", style = Examelon.type.bodyStrong, color = c.ink)
    }
    ExCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            if (repeat || listen) q.item.audioUrl?.let { url -> ListenButton(if (played) ListenState.Done else ListenState.Ready, { onPlay(url) }, enabled = !played && !recording && status != SpeakStatus.SENDING) }
            RecordButton(
                state = when {
                    status == SpeakStatus.SENDING -> RecordState.Checking
                    recording -> RecordState.Recording
                    status == SpeakStatus.SENT -> RecordState.Done
                    else -> RecordState.Ready
                },
                onClick = onRecord,
                elapsed = formatTime(recordedMs), allowed = formatTime(limitMs),
                // A recording to answer is heard first, as in the exam: the microphone waits until it has played. With no recording
                // to play (missing audio), the microphone is not held back, or the question could never be answered.
                enabled = status != SpeakStatus.SENDING && status != SpeakStatus.SENT && (!listen || q.item.audioUrl == null || (played && !listening)),
                caption = if (status == SpeakStatus.SENT) "Recorded" else null,
            )
        }
    }
    if (status == SpeakStatus.SENT) Text("Your answer is saved. Go on to the next question.", style = Examelon.type.caption, color = c.inkMuted)
    message?.let { Message(it) }
}

@Composable
private fun Result(out: MockResult, onFinished: () -> Unit, onOpenReview: (String) -> Unit) {
    val c = Examelon.colors
    ExCard(padding = Space.s5) {
        out.overall?.let { overall ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
                if (overall.cefr.isNotEmpty()) LevelBadge(overall.cefr, large = true)
                Column {
                    Text(overall.best, style = Examelon.type.heading2, color = c.ink)
                    if (overall.grade.isNotEmpty()) Text(overall.grade, style = Examelon.type.bodyStrong, color = c.ink)
                    Text("Overall, likely between ${overall.low} and ${overall.high} · ${out.scale}", style = Examelon.type.caption, color = c.inkMuted)
                }
            }
        } ?: Text("A section was not taken, so there is no overall score.", style = Examelon.type.body, color = c.inkMuted)
        out.sections.forEach { Score(it) }
        Text("You answered ${out.answered} of ${out.total} questions.", style = Examelon.type.caption, color = c.inkMuted)
        out.notes.forEach { Text(it, style = Examelon.type.caption, color = c.inkMuted) }
        if (out.result.hasReview) PrimaryButton("See what was right and wrong", { onOpenReview(out.result.id) }, Modifier.fillMaxWidth())
        if (out.result.hasReview) ExButton("Done", onFinished, Modifier.fillMaxWidth()) else PrimaryButton("Done", onFinished, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Score(s: MockScore) {
    val c = Examelon.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
        Text(s.label, Modifier.weight(1f), style = Examelon.type.bodyStrong, color = c.ink)
        Text(if (s.best == s.low && s.best == s.high) s.best else "${s.best}  (${s.low}–${s.high})", style = Examelon.type.body, color = c.inkMuted)
        if (s.cefr.isNotEmpty()) LevelBadge(s.cefr)
    }
}

/** The section's time as a large pill: green, amber for the last minute, red for the last 30 seconds. */
@Composable
private fun TimeLeft(seconds: Int) {
    val c = Examelon.colors
    val (background, text) = when {
        seconds <= 30 -> c.dangerSoft to c.danger
        seconds <= 60 -> c.warningSoft to c.warning
        else -> c.brandSoft to c.onBrandSoft
    }
    Row(
        Modifier.background(background, RoundedCornerShape(Radius.md)).padding(horizontal = Space.s3, vertical = Space.s1).semantics { contentDescription = "${seconds / 60} minutes ${seconds % 60} seconds left" },
        horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Time left", style = Examelon.type.label, color = text)
        Text("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = Examelon.type.scoreM, color = text)
    }
}
