package app.examelon.feature.exercises

import app.examelon.core.audio.rememberAudioPlayer
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.ExCard
import androidx.compose.foundation.layout.widthIn
import app.examelon.ui.components.Grid
import app.examelon.ui.components.GridCell
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.PageWidth
import app.examelon.ui.components.SplitPage
import app.examelon.ui.components.LoadingScreen
import app.examelon.ui.components.LoadingSpinner
import app.examelon.ui.components.PreparesFor
import app.examelon.ui.components.TaskTypeCard
import app.examelon.domain.practice.isTargetExam
import app.examelon.domain.practice.targetExamFirst
import app.examelon.shared.examLabels
import app.examelon.shared.exercise.TaskTypes
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.ProgressTrack
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.SkillKind
import app.examelon.ui.exercise.ItemActions
import app.examelon.ui.exercise.ItemBlock
import app.examelon.ui.exercise.Review
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val SkillKind.skill get() = when (this) {
    SkillKind.Grammar -> ExerciseSkill.GRAMMAR
    SkillKind.Vocabulary -> ExerciseSkill.VOCABULARY
    SkillKind.Writing -> ExerciseSkill.WRITING
    else -> ExerciseSkill.READING
}

private fun ExerciseSkill.kind() = when (this) {
    ExerciseSkill.GRAMMAR -> SkillKind.Grammar
    ExerciseSkill.VOCABULARY -> SkillKind.Vocabulary
    ExerciseSkill.READING -> SkillKind.Reading
    ExerciseSkill.WRITING -> SkillKind.Writing
    ExerciseSkill.LISTEN_WRITE -> SkillKind.Listening
    ExerciseSkill.READ_WRITE -> SkillKind.Reading
}

private fun ExerciseSkill.subtitle() = when (this) {
    ExerciseSkill.GRAMMAR -> "Short sets on one topic. Choose, type or put the words in order."
    ExerciseSkill.VOCABULARY -> "Words, phrases and collocations, in short sets."
    ExerciseSkill.READING -> "Read a text and answer questions about it."
    ExerciseSkill.LISTEN_WRITE -> "Listen, then write what you hear. Dictation, missing words, word order and more."
    ExerciseSkill.READ_WRITE -> "Read a text, then write about it: summaries, replies, reports and opinions."
    ExerciseSkill.WRITING -> "Essays, emails, summaries and graphs. Write, then get feedback on length, content and structure."
}

/**
 * The route: gets the ViewModel for [skill] and the state, and hands both to the stateless [ExerciseContent].
 * [targetExam] is the learner's target exam code, whose task types are listed first.
 */
@Composable
fun ExerciseScreen(skill: ExerciseSkill, onBack: () -> Unit, targetExam: String? = null) {
    val viewModel = koinViewModel<ExerciseViewModel>(key = skill.wire) { parametersOf(skill) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onIntent(ExerciseIntent.Open) }
    val player = rememberAudioPlayer()
    DisposableEffect(player) { onDispose { player.stop() } }
    ExerciseContent(state, viewModel::onIntent, onBack, onPlay = { player.play(it) }, targetExam = targetExam)
}

@Composable
fun ExerciseContent(state: ExerciseState, onIntent: (ExerciseIntent) -> Unit, onBack: () -> Unit, onPlay: (String) -> Unit = {}, targetExam: String? = null) {
    val c = Examelon.colors
    val kind = state.skill.kind()
    val choosingType = state.step == ExerciseStep.CHOOSE && state.topic == null
    // Choosing a task type waits for the types; a chosen type waits for its first page of sets.
    val firstLoad = state.step == ExerciseStep.CHOOSE && state.message == null && (if (choosingType) state.facets == null else !state.listLoaded)
    val listFailed = state.step == ExerciseStep.CHOOSE && state.message != null && (if (choosingType) state.facets == null else state.sets.isEmpty())
    if (listFailed || state.step == ExerciseStep.LOAD_FAILED || state.step == ExerciseStep.SUBMIT_FAILED) {
        val sending = state.step == ExerciseStep.SUBMIT_FAILED
        ErrorScreen(
            message = state.message ?: if (sending) "Your answers could not be sent." else "This could not load.",
            title = if (sending) "We couldn't send your answers" else "We couldn't load this",
            onRetry = { onIntent(ExerciseIntent.Reload) },
            onBack = when {
                sending -> null
                state.step == ExerciseStep.LOAD_FAILED -> { { onIntent(ExerciseIntent.BackToList) } }
                choosingType -> onBack
                else -> { { onIntent(ExerciseIntent.SetTopic(null)) } }
            },
            secondaryLabel = if (sending) "Review my answers" else null,
            onSecondary = if (sending) { { onIntent(ExerciseIntent.KeepEditing) } } else null,
        )
        return
    }
    if (firstLoad || state.step == ExerciseStep.LOADING || state.step == ExerciseStep.SUBMITTING) {
        LoadingScreen(
            when {
                state.step == ExerciseStep.SUBMITTING -> null
                firstLoad && choosingType -> onBack
                firstLoad -> { { onIntent(ExerciseIntent.SetTopic(null)) } }
                else -> { { onIntent(ExerciseIntent.BackToList) } }
            },
        )
        return
    }
    val type = state.topic?.let { TaskTypes.of(state.skill.wire, it) }
    FeatureScaffold(
        maxWidth = PageWidth.Wide,
        title = if (state.step == ExerciseStep.CHOOSE) type?.title ?: kind.label else kind.label,
        subtitle = if (state.step == ExerciseStep.CHOOSE && type != null) type.description.ifBlank { null } else state.skill.subtitle(),
        onBack = when {
            choosingType -> onBack
            state.step == ExerciseStep.CHOOSE -> { { onIntent(ExerciseIntent.SetTopic(null)) } }
            else -> { { onIntent(ExerciseIntent.BackToList) } }
        },
        headerTrailing = {
            state.set?.takeIf { state.step == ExerciseStep.PLAYING }?.let {
                Text("Question ${state.index + 1} of ${it.items.size}", style = Examelon.type.label, color = c.inkMuted)
            }
        },
        titleExtras = { Row(Modifier.padding(top = Space.s2)) { SkillChip(kind) } },
    ) {
        when (state.step) {
            ExerciseStep.CHOOSE -> if (choosingType) ChooseType(state, targetExam, onIntent) else ChooseSet(state, targetExam, onIntent)
            ExerciseStep.LOADING, ExerciseStep.SUBMITTING -> Unit // drawn full screen above
            ExerciseStep.LOAD_FAILED, ExerciseStep.SUBMIT_FAILED -> Unit // drawn full screen above
            ExerciseStep.PLAYING -> Playing(state, onIntent, onPlay)
            ExerciseStep.RESULT -> Result(state, onIntent)
        }
    }
}

// ───────────────────────────── choosing a task type, then a set ─────────────────────────────

@Composable
private fun ChooseType(state: ExerciseState, targetExam: String?, onIntent: (ExerciseIntent) -> Unit) {
    val c = Examelon.colors
    val facets = state.facets ?: return
    if (facets.topics.isEmpty()) {
        Text("No exercises here yet. More are on the way.", style = Examelon.type.body, color = c.inkMuted)
        return
    }
    val examsOf = facets.topicExams.associate { it.topic to it.exams }
    val types = facets.topics
        .map { it to TaskTypes.of(state.skill.wire, it.value) }
        .sortedBy { it.second.title }
        .targetExamFirst(targetExam) { examsOf[it.first.value].orEmpty() }
    val target = targetExam?.takeIf(::isTargetExam)?.let { examLabels(listOf(it)).first() }
    Text("Choose a type of task", style = Examelon.type.heading2, color = c.ink)
    Grid(types, minCell = GridCell.Wide) { (facet, type) ->
        val sets = if (facet.count == 1) "1 set" else "${facet.count} sets"
        TaskTypeCard(type.title, type.description, sets, examLabels(examsOf[facet.value].orEmpty()), target) { onIntent(ExerciseIntent.SetTopic(facet.value)) }
    }
}

@Composable
private fun ChooseSet(state: ExerciseState, targetExam: String?, onIntent: (ExerciseIntent) -> Unit) {
    val c = Examelon.colors
    val target = targetExam?.takeIf(::isTargetExam)?.let { examLabels(listOf(it)).first() }
    val facets = state.facets
    if (facets != null && facets.levels.size > 1) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
            Text("Level", style = Examelon.type.label, color = c.ink)
            Chips(listOf(null) + facets.levels.map { it.value }.sorted(), state.level, { it ?: "All" }) { onIntent(ExerciseIntent.SetLevel(it)) }
        }
    }
    when {
        state.loadingList && state.sets.isEmpty() -> Loading()
        state.sets.isEmpty() -> Text("No sets match these filters yet.", style = Examelon.type.body, color = c.inkMuted)
        else -> {
            Text("${state.total} sets · a random order each time", style = Examelon.type.caption, color = c.inkMuted)
            Grid(state.sets, minCell = GridCell.Wide) { SetCard(it, target) { onIntent(ExerciseIntent.StartSet(it.id)) } }
            if (state.canLoadMore) PrimaryButton("Show more sets", { onIntent(ExerciseIntent.LoadMore) }, Modifier.fillMaxWidth(), loading = state.loadingList)
        }
    }
}

@Composable
private fun SetCard(set: ExerciseSetSummary, target: String?, onClick: () -> Unit) {
    val c = Examelon.colors
    ExCard(spacing = Space.s2, onClick = onClick) {
        Text(set.title, style = Examelon.type.heading3, color = c.ink)
        Text("Level ${set.level} · ${if (set.itemCount == 1) "1 question" else "${set.itemCount} questions"}", style = Examelon.type.caption, color = c.inkMuted)
        PreparesFor(examLabels(set.exams), target = target)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(values: List<String?>, selected: String?, label: (String?) -> String, onSelect: (String?) -> Unit) {
    val c = Examelon.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        values.forEach { v ->
            val on = v == selected
            Text(
                label(v),
                Modifier
                    .defaultMinSize(minHeight = SizeTap)
                    .background(if (on) c.brandSoft else c.surface, RoundedCornerShape(Radius.md))
                    .border(1.dp, if (on) c.brand else c.borderStrong, RoundedCornerShape(Radius.md))
                    .clickable(role = Role.Button) { onSelect(v) }
                    .padding(horizontal = Space.s3, vertical = Space.s2),
                style = Examelon.type.label, color = if (on) c.brand else c.ink,
            )
        }
    }
}

// ───────────────────────────── answering ─────────────────────────────

@Composable
private fun Playing(state: ExerciseState, onIntent: (ExerciseIntent) -> Unit, onPlay: (String) -> Unit) {
    val set = state.set ?: return
    val item = state.item ?: return
    val c = Examelon.colors
    ProgressTrack((state.index + 1f) / set.items.size, c.brand, "Progress", state.index + 1, set.items.size)
    // A passage goes on the left. Short instructions alone stay with the question, so the left column is never nearly empty.
    val passage = set.passage
    val left: (@Composable ColumnScope.() -> Unit)? = if (passage == null) null else {
        {
            if (set.instructions.isNotBlank()) Text(set.instructions, style = Examelon.type.body, color = c.inkMuted)
            ExCard { Text(passage, style = Examelon.type.body, color = c.ink) }
        }
    }
    SplitPage(left = left) {
        if (left == null && set.instructions.isNotBlank()) Text(set.instructions, style = Examelon.type.body, color = c.inkMuted)
        ItemBlock(
            item, state.answers[item.id].orEmpty(),
            ItemActions(
                choose = { i, id -> onIntent(ExerciseIntent.Choose(i, id)) },
                setSlot = { i, slot, text -> onIntent(ExerciseIntent.SetSlot(i, slot, text)) },
                addPiece = { i, id -> onIntent(ExerciseIntent.AddPiece(i, id)) },
                removePiece = { i, id -> onIntent(ExerciseIntent.RemovePiece(i, id)) },
            ),
            onPlay,
        )
        state.message?.let { Text(it, style = Examelon.type.body, color = c.danger) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
            if (state.index > 0) QuietAction("Previous", { onIntent(ExerciseIntent.Previous) })
            if (state.isLast) PrimaryButton("Check my answers", { onIntent(ExerciseIntent.Submit) }, Modifier.weight(1f))
            else PrimaryButton("Next", { onIntent(ExerciseIntent.Next) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Result(state: ExerciseState, onIntent: (ExerciseIntent) -> Unit) {
    val c = Examelon.colors
    val result = state.result ?: return
    val set = state.set ?: return
    ExCard(spacing = Space.s2) {
        Text("Your score", style = Examelon.type.label, color = c.brand)
        Text("${result.percent}%", style = Examelon.type.displayL, color = c.ink)
        Text("${fmt(result.earned)} of ${fmt(result.max)} points", style = Examelon.type.body, color = c.ink)
        Text("A raw score on this set, not an official exam score.", style = Examelon.type.caption, color = c.inkMuted)
    }
    val reviews = result.items.associateBy { it.itemId }
    Grid(set.items.mapIndexedNotNull { i, item -> reviews[item.id]?.let { Triple(i + 1, item, it) } }, minCell = GridCell.Review, maxColumns = 2) { (n, item, review) -> Review(n, item, review) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PrimaryButton("Another set", { onIntent(ExerciseIntent.BackToList) }, Modifier.widthIn(max = PageWidth.Narrow).fillMaxWidth()) }
}

private fun fmt(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else ((v * 10).toLong() / 10.0).toString()

/** Under the filters, while a new list loads. */
@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(vertical = Space.s10), contentAlignment = Alignment.Center) { LoadingSpinner() }
}
