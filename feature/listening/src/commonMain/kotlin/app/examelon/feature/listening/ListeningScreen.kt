package app.examelon.feature.listening

import app.examelon.core.audio.rememberAudioPlayer
import app.examelon.domain.listening.ListeningSession
import app.examelon.domain.listening.TestMode
import app.examelon.domain.listening.formatClock
import app.examelon.domain.listening.slotCount
import app.examelon.shared.api.ListeningEngine
import app.examelon.shared.api.ListeningPart
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTestSummary
import app.examelon.shared.api.QuestionReview
import app.examelon.shared.api.TranscriptSegment
import app.examelon.shared.examLabels
import app.examelon.shared.exercise.TaskTypes
import app.examelon.domain.practice.isTargetExam
import app.examelon.domain.practice.targetExamFirst
import app.examelon.ui.components.TaskTypeCard
import app.examelon.ui.components.AnswerOption
import app.examelon.ui.components.ButtonKind
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.RemoteImage
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.Grid
import app.examelon.ui.components.GridCell
import app.examelon.ui.components.ExIconView
import app.examelon.ui.components.ExIcons
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.ExamHeader
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.SplitPage
import app.examelon.ui.components.PageWidth
import app.examelon.ui.components.ListenButton
import app.examelon.ui.components.ListenState
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.OptionState
import app.examelon.ui.components.PreparesFor
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SegmentedControl
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.SkillKind
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Listening practice tests, chosen by task type first. [exams] are the exam codes to list (empty: all); [title] names
 * the screen; [targetExam] is the learner's target exam code, whose task types come first.
 * Built from the existing components; the spec has no design for these screens yet (design-spec "Open items").
 */
@Composable
fun ListeningScreen(exams: List<String>, title: String, onBack: () -> Unit, targetExam: String? = null) {
    val player = rememberAudioPlayer()
    val viewModel = koinViewModel<ListeningViewModel>(parameters = { parametersOf(exams) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.onIntent(ListeningIntent.Open)
        viewModel.effects.collect {
            when (it) {
                is ListeningEffect.PlayAudio -> player.play(it.url)
                ListeningEffect.StopAudio -> player.stop()
            }
        }
    }
    DisposableEffect(player) { onDispose { player.stop() } }
    ListeningContent(
        state = state, title = title, playing = player.isPlaying, onIntent = viewModel::onIntent,
        onBack = { viewModel.onIntent(ListeningIntent.Close); onBack() }, targetExam = targetExam,
    )
}

/** The screen itself: draws [state] and reports what the learner does as intents. Previewable and testable. */
@Composable
fun ListeningContent(state: ListeningState, title: String, playing: Boolean, onIntent: (ListeningIntent) -> Unit, onBack: () -> Unit, targetExam: String? = null) {
    val c = Examelon.colors
    val session = state.session
    val inExam = session != null && session.mode == TestMode.EXAM && state.stage in setOf(Stage.RUNNING, Stage.SUBMITTING)
    when (state.stage) {
        Stage.LIST_FAILED -> {
            ErrorScreen(state.message ?: "The tests could not load.", { onIntent(ListeningIntent.Reload) }, onBack, title = "We couldn't load the tests")
            return
        }
        Stage.START_FAILED -> {
            ErrorScreen(state.message ?: "The test could not start.", { onIntent(ListeningIntent.Again) }, { onIntent(ListeningIntent.LeaveTest) }, title = "We couldn't start the test")
            return
        }
        Stage.SUBMIT_FAILED -> {
            val timeLeft = session?.expired == false
            ErrorScreen(
                message = (state.message ?: "Your answers could not be sent.") + if (session?.mode == TestMode.EXAM) " Your answers are kept and the clock is stopped." else "",
                title = "We couldn't send your answers",
                onRetry = { onIntent(ListeningIntent.Submit) },
                onBack = null,
                secondaryLabel = if (timeLeft) "Review my answers" else null,
                onSecondary = if (timeLeft) { { onIntent(ListeningIntent.ResumeAnswering) } } else null,
            )
            return
        }
        else -> Unit
    }
    if (state.stage == Stage.LOADING || state.stage == Stage.STARTING || state.stage == Stage.SUBMITTING) {
        LoadingScreen(if (state.stage == Stage.LOADING) onBack else null)
        return
    }
    val leave = { onIntent(ListeningIntent.LeaveTest) }
    when (state.stage) {
        Stage.LOADING, Stage.STARTING, Stage.SUBMITTING -> Unit // drawn full screen above
        Stage.LIST_FAILED, Stage.START_FAILED, Stage.SUBMIT_FAILED -> Unit // drawn full screen above
        Stage.LIST -> {
            val type = state.taskType?.let { TaskTypes.of(TaskTypes.LISTENING, it) }
            val target = targetExam?.takeIf(::isTargetExam)?.let { examLabels(listOf(it)).first() }
            FeatureScaffold(
                title = type?.title ?: title,
                subtitle = if (type != null) type.description.ifBlank { null } else "Practice with recordings and questions in each exam\u2019s format.",
                onBack = if (type != null) { { onIntent(ListeningIntent.ChooseType(null)) } } else onBack,
                maxWidth = PageWidth.Wide,
                titleExtras = { Row(Modifier.padding(top = Space.s2)) { SkillChip(SkillKind.Listening) } },
            ) { if (type == null) TypeList(state, targetExam, target, onIntent) else TestList(state, targetExam, target, onIntent) }
        }
        Stage.RUNNING -> if (session != null) {
            val practice = session.mode == TestMode.PRACTICE
            FeatureScaffold(
                maxWidth = PageWidth.Wide,
                title = if (practice) session.test.summary.title else null,
                onBack = if (practice) leave else null,
                headerTrailing = { Text("Part ${session.partIndex + 1} of ${session.test.parts.size}", style = Examelon.type.label, color = c.inkMuted) },
                pinnedHeader = if (inExam) {
                    {
                        val left = session.remainingSec ?: 0
                        ExamHeader(
                            title = session.part.title,
                            subtitle = session.test.summary.title,
                            time = formatClock(left),
                            total = session.totalQuestions,
                            done = session.answeredCount,
                            timerLow = left < 300,
                        )
                    }
                } else null,
            ) { Running(state, session, playing, onIntent) }
        }
        Stage.RESULT -> state.result?.let { FeatureScaffold(title = null, onBack = leave, maxWidth = PageWidth.Wide) { Result(state, it, onIntent) } }
    }
}

@Composable
private fun Message(text: String) = Text(text, style = Examelon.type.body, color = Examelon.colors.inkMuted)

// ───────────────────────────── the task types, then the list of tests ─────────────────────────────

/** [targetExam] is the code (for the order), [target] its label (for the tag). */
@Composable
private fun TypeList(state: ListeningState, targetExam: String?, target: String?, onIntent: (ListeningIntent) -> Unit) {
    state.message?.let { Message(it) }
    if (state.tests.isEmpty()) {
        Message("No listening tests yet. More are on the way.")
        return
    }
    val types = state.tests.groupBy { it.typeCode }
        .map { (code, tests) -> Triple(code, TaskTypes.of(TaskTypes.LISTENING, code), tests) }
        .sortedWith(compareBy({ it.first == OTHER_TASK_TYPE }, { it.second.title }))
        .targetExamFirst(targetExam) { (_, _, tests) -> tests.map { it.exam } }
    Text("Choose a type of task", style = Examelon.type.heading2, color = Examelon.colors.ink)
    Grid(types, minCell = GridCell.Wide) { (code, type, tests) ->
        val count = if (tests.size == 1) "1 test" else "${tests.size} tests"
        TaskTypeCard(type.title, type.description, count, examLabels(tests.map { it.exam }.distinct().sorted()), target) { onIntent(ListeningIntent.ChooseType(code)) }
    }
}

@Composable
private fun TestList(state: ListeningState, targetExam: String?, target: String?, onIntent: (ListeningIntent) -> Unit) {
    val c = Examelon.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        SegmentedControl(listOf("Practice", "Exam mode"), state.mode.ordinal, { onIntent(ListeningIntent.ChangeMode(TestMode.entries[it])) })
        Text(
            if (state.mode == TestMode.PRACTICE) "Replay as often as you like and check each answer as you go."
            else "Timed, with the exam’s replay limits and no feedback until you finish.",
            style = Examelon.type.caption, color = c.inkMuted,
        )
    }
    state.message?.let { Message(it) }
    val tests = state.testsOfType.targetExamFirst(targetExam) { listOf(it.exam) }
    if (tests.isEmpty()) {
        Message("No tests of this type yet. More are on the way.")
    } else {
        Grid(tests, minCell = GridCell.Wide) { TestCard(it, target) { onIntent(ListeningIntent.Start(it)) } }
    }
}

@Composable
private fun TestCard(test: ListeningTestSummary, target: String?, onClick: () -> Unit) {
    val c = Examelon.colors
    ExCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text(test.title, style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = c.ink)
                val minutes = test.timeLimitSec?.let { " · ${(it + 59) / 60} min" }.orEmpty()
                Text("${test.questionCount} questions$minutes", style = Examelon.type.caption, color = c.inkMuted)
                PreparesFor(examLabels(listOf(test.exam)), target = target)
            }
            ExIconView(ExIcons.Chevron, c.inkSubtle, size = Space.s5)
        }
    }
}

// ───────────────────────────── answering ─────────────────────────────

@Composable
private fun Running(state: ListeningState, session: ListeningSession, playing: Boolean, onIntent: (ListeningIntent) -> Unit) {
    val c = Examelon.colors
    val part = session.part
    val practice = session.mode == TestMode.PRACTICE
    // Left: what the part is about and its picture. Right: the recording, the questions and the buttons.
    val left: @Composable ColumnScope.() -> Unit = {
        Text(part.title, style = Examelon.type.heading3, color = c.ink, modifier = Modifier.fillMaxWidth())
        if (part.instructions.isNotBlank()) Text(part.instructions, style = Examelon.type.body, color = c.inkMuted, modifier = Modifier.fillMaxWidth())
        part.imageUrl?.let { RemoteImage(it, part.imageAlt.orEmpty()) }
    }
    // Two columns only beside a picture (SplitPage's rules).
    SplitPage(left = left, material = part.imageUrl != null) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            val canStart = playing || session.canPlay(part)
            ListenButton(
                state = when {
                    playing -> ListenState.Playing
                    session.playsOf(part) > 0 -> ListenState.Done
                    else -> ListenState.Ready
                },
                onClick = { onIntent(ListeningIntent.TogglePlay(playing)) },
                enabled = canStart,
            )
            session.playsLeft(part)?.let {
                Text(
                    if (it == 0) "No plays left" else if (it == 1) "1 play left" else "$it plays left",
                    style = Examelon.type.caption, color = c.inkMuted,
                )
            }
        }
        part.questions.forEach { q ->
            QuestionBlock(q, session, state.feedback[q.id], enabled = !session.expired, onIntent = onIntent)
            if (practice) {
                if (state.feedback[q.id] == null) {
                    ExButton(
                        if (state.checking == q.id) "Checking…" else "Check answer", { onIntent(ListeningIntent.Check(q)) },
                        enabled = session.isAnswered(q) && state.checking == null,
                    )
                } else {
                    Explanation(state.feedback.getValue(q.id), null)
                }
            }
        }
        state.message?.let { Message(it) }
        if (session.expired) Message("Time is up. Send your answers to see your score.")
        Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            when {
                session.expired -> PrimaryButton("Send answers", { onIntent(ListeningIntent.Submit) })
                session.isLastPart -> PrimaryButton(if (practice) "Finish and see results" else "Finish test", { onIntent(ListeningIntent.Submit) })
                else -> ExButton("Next part", { onIntent(ListeningIntent.NextPart) }, kind = if (practice) ButtonKind.Secondary else ButtonKind.Exam)
            }
            if (practice && session.partIndex > 0) QuietAction("Previous part", { onIntent(ListeningIntent.PreviousPart) })
        }
    }
}

private fun optionKey(id: String) = id.uppercase()

@Composable
private fun QuestionBlock(q: ListeningQuestion, session: ListeningSession, review: QuestionReview?, enabled: Boolean, onIntent: (ListeningIntent) -> Unit) {
    val c = Examelon.colors
    val locked = review != null || !enabled
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Text(q.prompt, style = Examelon.type.heading3, color = c.ink)
        if (q.engine == ListeningEngine.MULTIPLE_CHOICE && q.selectCount > 1) {
            Text("Choose ${q.selectCount} answers.", style = Examelon.type.caption, color = c.inkMuted)
        }
        val answer = session.answer(q)
        when (q.engine) {
            ListeningEngine.MULTIPLE_CHOICE, ListeningEngine.TRUE_FALSE_NG ->
                q.options.forEach { o ->
                    AnswerOption(optionKey(o.id), o.text, optionState(o.id, o.id in answer, review?.key?.correct), { onIntent(ListeningIntent.Choose(q, o.id)) }, enabled = !locked)
                }
            // Mock tests only: a practice test never holds one (the content checks refuse it).
            ListeningEngine.SELECT_WORDS -> Unit
            ListeningEngine.FILL_BLANKS, ListeningEngine.DICTATION, ListeningEngine.WRITTEN_RESPONSE ->
                repeat(q.slotCount) { i ->
                    ExTextField(
                        value = answer.getOrNull(i).orEmpty(),
                        onValueChange = { onIntent(ListeningIntent.SetSlot(q, i, it)) },
                        label = q.slotLabels.getOrNull(i) ?: "Your answer",
                        enabled = !locked,
                    )
                }
            ListeningEngine.MATCHING ->
                repeat(q.slotCount) { i ->
                    Text(q.slotLabels.getOrNull(i).orEmpty(), style = Examelon.type.label, color = c.ink)
                    q.options.forEach { o ->
                        AnswerOption(
                            optionKey(o.id), o.text,
                            optionState(o.id, answer.getOrNull(i) == o.id, review?.key?.slots?.getOrNull(i)),
                            { onIntent(ListeningIntent.SetSlot(q, i, o.id)) }, enabled = !locked,
                        )
                    }
                }
        }
    }
}

/** Choices show the key only once there is a review: the right option is Correct, a wrong pick is Incorrect. */
private fun optionState(id: String, selected: Boolean, correct: List<String>?): OptionState = when {
    correct == null -> if (selected) OptionState.Selected else OptionState.Default
    id in correct -> OptionState.Correct
    selected -> OptionState.Incorrect
    else -> OptionState.Default
}

@Composable
private fun Explanation(review: QuestionReview, transcript: List<TranscriptSegment>?) {
    val c = Examelon.colors
    ExCard(spacing = Space.s2) {
        val verdict = when {
            review.correct -> "Correct"
            review.earned > 0 -> "Partly correct"
            else -> "Not quite"
        }
        Text(verdict, style = Examelon.type.label, color = if (review.correct) c.success else c.inkMuted)
        if (review.key.slots.isNotEmpty()) {
            Text("Accepted answer: " + review.key.slots.joinToString(" · ") { it.first() }, style = Examelon.type.body, color = c.ink)
        }
        if (review.explanation.isNotBlank()) Text(review.explanation, style = Examelon.type.body, color = c.inkMuted)
        review.evidence?.let { ev ->
            val lines = transcript.orEmpty().filter { it.endMs > ev.startMs && it.startMs < ev.endMs }
            if (lines.isNotEmpty()) {
                Text("Where you hear it", style = Examelon.type.label, color = c.ink)
                Column(Modifier.fillMaxWidth().background(c.brandSoft, RoundedCornerShape(Radius.md)).padding(Space.s3)) {
                    lines.forEach { Text(lineText(it), style = Examelon.type.body, color = c.ink) }
                }
            }
        }
    }
}

private fun lineText(s: TranscriptSegment) = if (s.speaker != null) "${s.speaker}: ${s.text}" else s.text

// ───────────────────────────── the result ─────────────────────────────

@Composable
private fun Result(state: ListeningState, result: ListeningResult, onIntent: (ListeningIntent) -> Unit) {
    val c = Examelon.colors
    val session = state.session
    ExCard(spacing = Space.s2) {
        Text("Your score", style = Examelon.type.label, color = c.brand)
        Text("${result.percent}%", style = Examelon.type.displayL, color = c.ink)
        Text("${fmt(result.earned)} of ${fmt(result.max)} points", style = Examelon.type.body, color = c.ink)
        Text(
            "A raw score on this practice test, not an official exam score.",
            style = Examelon.type.caption, color = c.inkMuted,
        )
    }
    val transcripts = result.passages.associate { it.passageId to it.transcript }
    val reviews = result.questions.associateBy { it.questionId }
    session?.test?.parts?.forEach { part ->
        Text(part.title, style = Examelon.type.heading2, color = c.ink)
        part.imageUrl?.let { RemoteImage(it, part.imageAlt.orEmpty()) }
        Grid(part.questions.mapNotNull { q -> reviews[q.id]?.let { q to it } }, minCell = GridCell.Review, maxColumns = 2) { (q, review) ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                ResultQuestion(q, review)
                Explanation(review, transcripts[part.passageId])
            }
        }
        Transcript(part, transcripts[part.passageId].orEmpty())
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        PrimaryButton("Try again", { onIntent(ListeningIntent.Again) })
        ExButton("Back to tests", { onIntent(ListeningIntent.LeaveTest) })
    }
}

private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else ((v * 10).toInt() / 10.0).toString()

/** The question with the learner's answer marked against the key. Read-only. */
@Composable
private fun ResultQuestion(q: ListeningQuestion, review: QuestionReview) {
    val c = Examelon.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Text(q.prompt, style = Examelon.type.heading3, color = c.ink)
        when (q.engine) {
            ListeningEngine.MULTIPLE_CHOICE, ListeningEngine.TRUE_FALSE_NG ->
                q.options.forEach { o ->
                    AnswerOption(optionKey(o.id), o.text, optionState(o.id, o.id in review.answer, review.key.correct), {}, enabled = false)
                }
            ListeningEngine.SELECT_WORDS -> Unit
            ListeningEngine.FILL_BLANKS, ListeningEngine.DICTATION, ListeningEngine.WRITTEN_RESPONSE ->
                repeat(q.slotCount) { i ->
                    val mine = review.answer.getOrNull(i).orEmpty()
                    Text(
                        (q.slotLabels.getOrNull(i)?.let { "$it: " } ?: "Your answer: ") + mine.ifBlank { "(no answer)" },
                        style = Examelon.type.body, color = c.ink,
                    )
                }
            ListeningEngine.MATCHING ->
                repeat(q.slotCount) { i ->
                    val mine = q.options.firstOrNull { it.id == review.answer.getOrNull(i) }?.text ?: "(no answer)"
                    Text("${q.slotLabels.getOrNull(i).orEmpty()}: $mine", style = Examelon.type.body, color = c.ink)
                }
        }
    }
}

@Composable
private fun Transcript(part: ListeningPart, lines: List<TranscriptSegment>) {
    var open by remember(part.passageId) { mutableStateOf(false) }
    val c = Examelon.colors
    QuietAction(if (open) "Hide transcript" else "Show transcript", { open = !open })
    if (open) ExCard(spacing = Space.s2) { lines.forEach { Text(lineText(it), style = Examelon.type.body, color = c.ink) } }
}
