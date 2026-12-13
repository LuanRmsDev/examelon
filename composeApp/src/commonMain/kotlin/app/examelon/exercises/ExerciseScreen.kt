package app.examelon.exercises

import app.examelon.ui.components.ErrorScreen
import androidx.compose.foundation.layout.Box
import app.examelon.ui.components.FeatureScaffold
import app.examelon.ui.components.LoadingSpinner
import app.examelon.ui.components.LoadingScreen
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ItemReview
import app.examelon.ui.components.AnswerOption
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.OptionState
import app.examelon.audio.rememberAudioPlayer
import app.examelon.shared.scoring.WritingScoring
import app.examelon.ui.components.PreparesFor
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.ProgressTrack
import app.examelon.ui.components.QuietAction
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.SkillKind
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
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

/** The route: gets the ViewModel for [skill] and the state, and hands both to the stateless [ExerciseContent]. */
@Composable
fun ExerciseScreen(skill: ExerciseSkill, onBack: () -> Unit) {
    val viewModel = koinViewModel<ExerciseViewModel>(key = skill.wire) { parametersOf(skill) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.onIntent(ExerciseIntent.Open) }
    val player = rememberAudioPlayer()
    DisposableEffect(player) { onDispose { player.stop() } }
    ExerciseContent(state, viewModel::onIntent, onBack, onPlay = { player.play(it) })
}

@Composable
fun ExerciseContent(state: ExerciseState, onIntent: (ExerciseIntent) -> Unit, onBack: () -> Unit, onPlay: (String) -> Unit = {}) {
    val c = Examelon.colors
    val kind = state.skill.kind()
    val firstLoad = state.step == ExerciseStep.CHOOSE && !state.listLoaded && state.message == null
    val listFailed = state.step == ExerciseStep.CHOOSE && state.sets.isEmpty() && state.message != null
    if (listFailed || state.step == ExerciseStep.LOAD_FAILED || state.step == ExerciseStep.SUBMIT_FAILED) {
        val sending = state.step == ExerciseStep.SUBMIT_FAILED
        ErrorScreen(
            message = state.message ?: if (sending) "Your answers could not be sent." else "This could not load.",
            title = if (sending) "We couldn't send your answers" else "We couldn't load this",
            onRetry = { onIntent(ExerciseIntent.Reload) },
            onBack = if (sending) null else if (state.step == ExerciseStep.LOAD_FAILED) { { onIntent(ExerciseIntent.BackToList) } } else onBack,
            secondaryLabel = if (sending) "Review my answers" else null,
            onSecondary = if (sending) { { onIntent(ExerciseIntent.KeepEditing) } } else null,
        )
        return
    }
    if (firstLoad || state.step == ExerciseStep.LOADING || state.step == ExerciseStep.SUBMITTING) {
        LoadingScreen(
            when {
                state.step == ExerciseStep.SUBMITTING -> null
                firstLoad -> onBack
                else -> { { onIntent(ExerciseIntent.BackToList) } }
            },
        )
        return
    }
    val inList = state.step == ExerciseStep.CHOOSE
    FeatureScaffold(
        title = kind.label,
        subtitle = state.skill.subtitle(),
        onBack = if (inList) onBack else { { onIntent(ExerciseIntent.BackToList) } },
        headerTrailing = {
            state.set?.takeIf { state.step == ExerciseStep.PLAYING }?.let {
                Text("Question ${state.index + 1} of ${it.items.size}", style = Examelon.type.label, color = c.inkMuted)
            }
        },
        titleExtras = { Row(Modifier.padding(top = Space.s2)) { SkillChip(kind) } },
    ) {
        when (state.step) {
            ExerciseStep.CHOOSE -> ChooseSet(state, onIntent)
            ExerciseStep.LOADING, ExerciseStep.SUBMITTING -> Unit // drawn full screen above
            ExerciseStep.LOAD_FAILED, ExerciseStep.SUBMIT_FAILED -> Unit // drawn full screen above
            ExerciseStep.PLAYING -> Playing(state, onIntent, onPlay)
            ExerciseStep.RESULT -> Result(state, onIntent)
        }
    }
}

// ───────────────────────────── choosing a set ─────────────────────────────

@Composable
private fun ChooseSet(state: ExerciseState, onIntent: (ExerciseIntent) -> Unit) {
    val c = Examelon.colors
    val facets = state.facets
    if (facets != null && facets.sets > 0) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
            Text("Level", style = Examelon.type.label, color = c.ink)
            Chips(listOf(null) + facets.levels.map { it.value }.sorted(), state.level, { it ?: "All" }) { onIntent(ExerciseIntent.SetLevel(it)) }
            Text("Topic", style = Examelon.type.label, color = c.ink)
            Chips(listOf(null) + facets.topics.map { it.value }.sorted(), state.topic, { it?.let(::topicLabel) ?: "All" }) { onIntent(ExerciseIntent.SetTopic(it)) }
        }
    }
    when {
        state.loadingList && state.sets.isEmpty() -> Loading()
        state.sets.isEmpty() -> Text("No sets match these filters yet.", style = Examelon.type.body, color = c.inkMuted)
        else -> {
            Text("${state.total} sets · a random order each time", style = Examelon.type.caption, color = c.inkMuted)
            state.sets.forEach { SetCard(it) { onIntent(ExerciseIntent.StartSet(it.id)) } }
            if (state.canLoadMore) PrimaryButton("Show more sets", { onIntent(ExerciseIntent.LoadMore) }, Modifier.fillMaxWidth(), loading = state.loadingList)
        }
    }
}

@Composable
private fun SetCard(set: ExerciseSetSummary, onClick: () -> Unit) {
    val c = Examelon.colors
    ExCard(Modifier.clickable(role = Role.Button, onClick = onClick), spacing = Space.s2) {
        Text(set.title, style = Examelon.type.heading3, color = c.ink)
        Text("${topicLabel(set.topic)} · Level ${set.level} · ${set.itemCount} questions", style = Examelon.type.caption, color = c.inkMuted)
        PreparesFor(app.examelon.shared.examLabels(set.exams))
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
                    .defaultMinSize(minHeight = 40.dp)
                    .background(if (on) c.brandSoft else c.surface, RoundedCornerShape(Radius.md))
                    .border(1.dp, if (on) c.brand else c.borderStrong, RoundedCornerShape(Radius.md))
                    .clickable(role = Role.Button) { onSelect(v) }
                    .padding(horizontal = Space.s3, vertical = Space.s2),
                style = Examelon.type.label, color = if (on) c.brand else c.ink,
            )
        }
    }
}

internal fun topicLabel(code: String): String = code.replace('_', ' ').replaceFirstChar { it.uppercase() }

// ───────────────────────────── answering ─────────────────────────────

@Composable
private fun Playing(state: ExerciseState, onIntent: (ExerciseIntent) -> Unit, onPlay: (String) -> Unit) {
    val set = state.set ?: return
    val item = state.item ?: return
    val c = Examelon.colors
    ProgressTrack((state.index + 1f) / set.items.size, c.brand, "Progress", state.index + 1, set.items.size)
    if (set.instructions.isNotBlank()) Text(set.instructions, style = Examelon.type.caption, color = c.inkMuted)
    set.passage?.let { ExCard { Text(it, style = Examelon.type.body, color = c.ink) } }
    ItemBlock(item, state.answers[item.id].orEmpty(), onIntent, onPlay)
    state.message?.let { Text(it, style = Examelon.type.body, color = c.danger) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
        if (state.index > 0) QuietAction("Previous", { onIntent(ExerciseIntent.Previous) })
        if (state.isLast) PrimaryButton("Check my answers", { onIntent(ExerciseIntent.Submit) }, Modifier.weight(1f))
        else PrimaryButton("Next", { onIntent(ExerciseIntent.Next) }, Modifier.weight(1f))
    }
}

@Composable
internal fun ItemBlock(item: ExerciseItem, answer: List<String>, onIntent: (ExerciseIntent) -> Unit, onPlay: (String) -> Unit) {
    val c = Examelon.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Text(item.prompt, style = Examelon.type.heading3, color = c.ink)
        item.audioUrl?.let { url -> PrimaryButton("Play the audio", { onPlay(url) }, Modifier.fillMaxWidth()) }
        if (item.engine == ExerciseEngine.MULTIPLE_CHOICE && item.selectCount > 1) {
            Text("Choose ${item.selectCount} answers.", style = Examelon.type.caption, color = c.inkMuted)
        }
        when (item.engine) {
            ExerciseEngine.MULTIPLE_CHOICE, ExerciseEngine.TRUE_FALSE_NG ->
                item.options.forEachIndexed { i, o ->
                    AnswerOption(KEYS.getOrNull(i)?.toString() ?: "•", o.text, if (o.id in answer) OptionState.Selected else OptionState.Default, { onIntent(ExerciseIntent.Choose(item, o.id)) })
                }
            ExerciseEngine.FILL_BLANKS ->
                repeat(item.slotCount) { i ->
                    ExTextField(answer.getOrNull(i).orEmpty(), { onIntent(ExerciseIntent.SetSlot(item, i, it)) }, item.slotLabels.getOrNull(i) ?: "Your answer")
                }
            ExerciseEngine.MATCHING ->
                repeat(item.slotCount) { i ->
                    Text(item.slotLabels.getOrNull(i).orEmpty(), style = Examelon.type.label, color = c.ink)
                    item.options.forEachIndexed { k, o ->
                        AnswerOption(KEYS.getOrNull(k)?.toString() ?: "•", o.text, if (answer.getOrNull(i) == o.id) OptionState.Selected else OptionState.Default, { onIntent(ExerciseIntent.SetSlot(item, i, o.id)) })
                    }
                }
            ExerciseEngine.ORDERING -> Ordering(item, answer, onIntent)
            ExerciseEngine.DICTATION -> ExTextField(answer.firstOrNull().orEmpty(), { onIntent(ExerciseIntent.SetSlot(item, 0, it)) }, "Type what you hear", minLines = 3)
            ExerciseEngine.WRITTEN_RESPONSE -> Writing(item, answer.firstOrNull().orEmpty()) { onIntent(ExerciseIntent.SetSlot(item, 0, it)) }
        }
    }
}

private const val KEYS = "ABCDEFGH"

/** A text area with a word counter that turns green inside the asked range. */
@Composable
private fun Writing(item: ExerciseItem, text: String, onChange: (String) -> Unit) {
    val c = Examelon.colors
    val words = WritingScoring.wordCount(text)
    val inRange = words >= item.minWords && (item.maxWords == 0 || words <= item.maxWords)
    Text("Write ${item.minWords} to ${item.maxWords} words.", style = Examelon.type.caption, color = c.inkMuted)
    ExTextField(text, onChange, "Your text", minLines = 10)
    Text("$words words", style = Examelon.type.label, color = if (inRange) c.success else c.inkMuted)
}

/** The pieces still to place, then the sentence so far: tap a piece to add it, tap it in the sentence to take it back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ordering(item: ExerciseItem, answer: List<String>, onIntent: (ExerciseIntent) -> Unit) {
    val c = Examelon.colors
    Text("Your sentence", style = Examelon.type.label, color = c.ink)
    FlowRow(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).background(c.surfaceSunken, RoundedCornerShape(Radius.md)).padding(Space.s2),
        horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        answer.forEach { id ->
            val text = item.options.firstOrNull { it.id == id }?.text ?: return@forEach
            Piece(text, selected = true) { onIntent(ExerciseIntent.RemovePiece(item, id)) }
        }
    }
    Text("Pieces", style = Examelon.type.label, color = c.ink)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        item.options.filter { it.id !in answer }.forEach { o -> Piece(o.text, selected = false) { onIntent(ExerciseIntent.AddPiece(item, o.id)) } }
    }
}

@Composable
private fun Piece(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = Examelon.colors
    Text(
        text,
        Modifier
            .defaultMinSize(minHeight = 44.dp)
            .background(if (selected) c.brandSoft else c.surface, RoundedCornerShape(Radius.md))
            .border(1.dp, if (selected) c.brand else c.borderStrong, RoundedCornerShape(Radius.md))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s3, vertical = Space.s2),
        style = Examelon.type.body, color = c.ink,
    )
}

// ───────────────────────────── the result ─────────────────────────────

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
    set.items.forEachIndexed { i, item -> reviews[item.id]?.let { Review(i + 1, item, it) } }
    PrimaryButton("Another set", { onIntent(ExerciseIntent.BackToList) }, Modifier.fillMaxWidth())
}

@Composable
internal fun Review(number: Int, item: ExerciseItem, review: ItemReview) {
    val c = Examelon.colors
    val written = item.engine == ExerciseEngine.WRITTEN_RESPONSE
    val given = ExerciseAnswers.describe(item, review.answer).ifBlank { "No answer" }
    ExCard(spacing = Space.s4) {
        // The question and how it went, then one labeled block per part, so each part is told apart by its label and box, not only by its tone.
        Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
            Text(if (review.correct) "Correct" else if (review.earned > 0) "Partly correct" else "Not quite", style = Examelon.type.label, color = if (review.correct) c.success else c.danger)
            Text("$number. ${item.prompt}", style = Examelon.type.heading3, color = c.ink)
        }
        ReviewSection(if (written) "Your text" else "Your answer") { AnswerBox(given, c.surfaceSunken, c.ink) }
        if (written) ReviewSection("Model answer") { AnswerBox(ExerciseAnswers.describeKey(item, review.key), c.brandSoft, c.ink) }
        else if (!review.correct) ReviewSection("Right answer") { AnswerBox(ExerciseAnswers.describeKey(item, review.key), c.brandSoft, c.ink) }
        if (review.feedback.isNotEmpty()) ReviewSection("Feedback") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
                review.feedback.forEach {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                        Text("\u2022", style = Examelon.type.body, color = c.inkMuted)
                        Text(it, Modifier.weight(1f), style = Examelon.type.body, color = c.ink)
                    }
                }
            }
        }
        if (review.explanation.isNotBlank()) ReviewSection("Explanation") { Text(review.explanation, style = Examelon.type.body, color = c.inkMuted) }
    }
}

/** A small label over its content. */
@Composable
private fun ReviewSection(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s1)) {
        Text(label, style = Examelon.type.label, color = Examelon.colors.inkMuted)
        content()
    }
}

/** An answer shown apart from the text around it: a tinted box with `radius-md`. */
@Composable
private fun AnswerBox(text: String, fill: Color, ink: Color) {
    Box(Modifier.fillMaxWidth().background(fill, RoundedCornerShape(Radius.md)).padding(Space.s3)) {
        Text(text, style = Examelon.type.body, color = ink)
    }
}

private fun fmt(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else ((v * 10).toLong() / 10.0).toString()

/** Under the filters, while a new list loads. */
@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().padding(vertical = Space.s10), contentAlignment = Alignment.Center) { LoadingSpinner() }
}

