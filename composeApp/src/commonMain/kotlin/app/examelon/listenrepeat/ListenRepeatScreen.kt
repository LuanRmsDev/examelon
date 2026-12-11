package app.examelon.listenrepeat

import app.examelon.ui.components.ErrorScreen
import app.examelon.ui.components.BackAction
import app.examelon.ui.components.LoadingScreen
import org.koin.core.parameter.parametersOf
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import app.examelon.audio.rememberAudioPlayer
import app.examelon.audio.rememberAudioRecorder
import app.examelon.shared.examLabels
import app.examelon.shared.LISTEN_REPEAT_EXAMS
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.shared.api.FilterOptions
import app.examelon.shared.api.Rating
import app.examelon.shared.api.WordResult
import app.examelon.shared.api.WordStatus
import app.examelon.ui.components.ExamTag
import app.examelon.ui.components.PreparesFor
import app.examelon.ui.components.AlertMark
import app.examelon.ui.components.ExButton
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ListenButton
import app.examelon.ui.components.ListenState
import app.examelon.ui.components.RecordButton
import app.examelon.ui.components.RecordState
import app.examelon.ui.components.SkillChip
import app.examelon.ui.components.SkillKind
import app.examelon.ui.components.WordChip
import app.examelon.ui.components.WordFeedback
import app.examelon.ui.theme.SizeTap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space

@Composable
fun ListenRepeatScreen(defaultAccents: Set<String>, onBack: () -> Unit) {
    val player = rememberAudioPlayer()
    val recorder = rememberAudioRecorder()
    val viewModel = koinViewModel<ListenRepeatViewModel>(parameters = { parametersOf(defaultAccents) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.onIntent(ListenRepeatIntent.Open)
        viewModel.effects.collect { effect ->
            when (effect) {
                is ListenRepeatEffect.PlayAudio -> player.play(effect.url) { viewModel.onIntent(ListenRepeatIntent.ClipFinished(effect.clipId)) }
                ListenRepeatEffect.StopAudio -> player.stop()
                is ListenRepeatEffect.Prefetch -> player.prefetch(effect.url)
                ListenRepeatEffect.StartRecorder -> launch { viewModel.onIntent(ListenRepeatIntent.RecorderStarted(recorder.start())) }
                ListenRepeatEffect.StopRecorder -> launch { viewModel.onIntent(ListenRepeatIntent.RecorderStopped(recorder.stop())) }
                ListenRepeatEffect.CancelRecorder -> recorder.cancel()
            }
        }
    }
    // The screen going away (rotation included) takes the speaker and the microphone with it.
    DisposableEffect(player, recorder) { onDispose { player.stop(); recorder.cancel() } }
    ListenRepeatContent(state, playing = player.isPlaying, onIntent = viewModel::onIntent, onBack = { viewModel.onIntent(ListenRepeatIntent.Close); onBack() })
}

/** The screen itself: draws [state] and reports what the learner does as intents. Previewable and testable. */
@Composable
fun ListenRepeatContent(state: ListenRepeatState, playing: Boolean, onIntent: (ListenRepeatIntent) -> Unit, onBack: () -> Unit) {
    val c = Examelon.colors
    if (state.step == Step.LOADING) {
        LoadingScreen(onBack)
        return
    }
    if (state.step == Step.LOAD_FAILED) {
        ErrorScreen(state.message ?: "The exercise could not load.", { onIntent(ListenRepeatIntent.Reload) }, onBack, title = "We couldn't load the exercise")
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        // Wide windows get the filters as a permanent side panel; phones get a bottom sheet.
        val wide = maxWidth >= WideWidth
        Column(
            Modifier.widthIn(max = if (wide) 1000.dp else 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.s4, vertical = Space.s4),
            verticalArrangement = Arrangement.spacedBy(Space.s6),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BackAction(onBack)
                if (state.total > 0) {
                    Text("Clip ${state.number} of ${state.total}", style = Examelon.type.label, color = c.inkMuted)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text("Listen & repeat", style = Examelon.type.heading1, color = c.ink)
                Text("Listen, then say exactly what you heard.", style = Examelon.type.body, color = c.inkMuted)
                PreparesFor(examLabels(LISTEN_REPEAT_EXAMS))
                Row(Modifier.padding(top = Space.s2), horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
                    SkillChip(SkillKind.Listening)
                    SkillChip(SkillKind.Speaking)
                }
            }
            if (wide) {
                var panelOpen by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.Top) {
                    if (panelOpen) FilterSidebar(state, onIntent, Modifier.width(300.dp), onHide = { panelOpen = false })
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.s6),
                    ) {
                        // With the panel hidden, the exercise stays a readable column and the summary reopens it.
                        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s6)) {
                            if (!panelOpen && state.options != null) {
                                FilterSummaryCard(state, "Show") { panelOpen = true }
                            }
                            Exercise(state, playing, onIntent)
                        }
                    }
                }
            } else {
                if (state.step != Step.RECORDING && state.step != Step.SCORING) FilterPanel(state, onIntent)
                Exercise(state, playing, onIntent)
            }
        }
    }
}

@Composable
private fun Exercise(state: ListenRepeatState, playing: Boolean, onIntent: (ListenRepeatIntent) -> Unit) {
    val c = Examelon.colors
    when (state.step) {
        Step.NO_MATCH -> Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            Message("No clips match these filters.")
            QuietAction("Clear filters", { onIntent(ListenRepeatIntent.ClearFilters) })
        }
        Step.LOADING -> Unit // drawn full screen above
        Step.LOAD_FAILED -> Unit // drawn full screen above
        else -> Practice(state, playing, onIntent)
    }
}

private fun ClipLength.label() = when (this) {
    ClipLength.SHORT -> "Short (up to 5 words)"
    ClipLength.MEDIUM -> "Medium (6\u20138 words)"
    ClipLength.LONG -> "Long (9+ words)"
}

/** At this width and above the filters sit in a side panel next to the exercise. */
private val WideWidth = 840.dp

/** Wide windows: filters always visible beside the exercise, no extra tap needed. */
@Composable
private fun FilterSidebar(state: ListenRepeatState, onIntent: (ListenRepeatIntent) -> Unit, modifier: Modifier = Modifier, onHide: () -> Unit) {
    val options = state.options ?: return
    val c = Examelon.colors
    ExCard(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Filters", style = Examelon.type.heading3, color = c.ink)
            QuietAction("Hide", onHide)
        }
        FilterChoices(state, onIntent, options, enabled = state.step != Step.RECORDING && state.step != Step.SCORING)
    }
}

/** What is selected, as one line, and a button to change it. */
@Composable
private fun FilterSummaryCard(state: ListenRepeatState, action: String, onClick: () -> Unit) {
    val c = Examelon.colors
    val accentSummary = when (state.accents.size) {
        0 -> "All accents"
        1 -> state.accents.first()
        else -> "${state.accents.size} accents"
    }
    val lengthSummary = when (state.lengths.size) {
        0 -> "Any length"
        else -> state.lengths.sorted().joinToString(", ") { it.name.lowercase().replaceFirstChar(Char::uppercase) }
    }
    ExCard(Modifier.clickable(role = Role.Button, onClick = onClick), padding = Space.s4, spacing = 0.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            Column(Modifier.weight(1f)) {
                Text("Filters", style = Examelon.type.bodyStrong, color = c.ink)
                Text("$accentSummary \u00B7 $lengthSummary", style = Examelon.type.caption, color = c.inkMuted)
            }
            Text(action, style = Examelon.type.label, color = c.brand)
        }
    }
}

/** Phones and narrow windows: a summary card that opens a bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterPanel(state: ListenRepeatState, onIntent: (ListenRepeatIntent) -> Unit) {
    val options = state.options ?: return
    val c = Examelon.colors
    var open by remember { mutableStateOf(false) }
    FilterSummaryCard(state, "Edit") { open = true }
    if (open) {
        ModalBottomSheet(
            onDismissRequest = { open = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surface,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Space.s6).padding(bottom = Space.s6),
                verticalArrangement = Arrangement.spacedBy(Space.s4),
            ) {
                Text("Filters", style = Examelon.type.heading2, color = c.ink)
                FilterChoices(state, onIntent, options)
                PrimaryButton("Done", { open = false })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChoices(state: ListenRepeatState, onIntent: (ListenRepeatIntent) -> Unit, options: FilterOptions, enabled: Boolean = true) {
    val c = Examelon.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Text("Accent", style = Examelon.type.label, color = c.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            options.accents.forEach { a ->
                FilterChip("${a.name} (${a.count})", a.name in state.accents, enabled) { onIntent(ListenRepeatIntent.ToggleAccent(a.name)) }
            }
        }
        Text("Sentence length", style = Examelon.type.label, color = c.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            options.lengths.forEach { l ->
                FilterChip("${l.length.label()} (${l.count})", l.length in state.lengths, enabled) { onIntent(ListenRepeatIntent.ToggleLength(l.length)) }
            }
        }
        if (state.accents.isNotEmpty() || state.lengths.isNotEmpty()) {
            QuietAction("Clear filters", { onIntent(ListenRepeatIntent.ClearFilters) }, enabled = enabled)
        }
    }
}

/** A filter toggle. Selected is `brand-soft` with a `brand` outline and a check, so color is never the only signal. */
@Composable
internal fun FilterChip(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.md)
    Box(
        Modifier
            .defaultMinSize(minHeight = SizeTap)
            .background(if (selected) c.brandSoft else c.surface, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.brand else c.borderStrong, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = Space.s3, vertical = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (selected) "\u2713 $text" else text,
            style = Examelon.type.label,
            color = if (!enabled) c.inkSubtle else if (selected) c.onBrandSoft else c.ink,
        )
    }
}

@Composable
private fun Practice(state: ListenRepeatState, playing: Boolean, onIntent: (ListenRepeatIntent) -> Unit) {
    val c = Examelon.colors
    val busy = state.step == Step.SCORING
    val recording = state.step == Step.RECORDING
    val listened = state.hasListened

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s6)) {
        ExCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                ListenButton(
                    state = if (playing) ListenState.Playing else if (listened) ListenState.Done else ListenState.Ready,
                    onClick = { onIntent(ListenRepeatIntent.TogglePlay(playing)) },
                    enabled = !recording && !busy,
                )
                RecordButton(
                    state = when {
                        busy -> RecordState.Checking
                        recording -> RecordState.Recording
                        state.step == Step.RESULT -> RecordState.Done
                        else -> RecordState.Ready
                    },
                    onClick = { onIntent(if (recording) ListenRepeatIntent.StopRecording else ListenRepeatIntent.StartRecording) },
                    elapsed = formatTime(state.elapsedMs),
                    allowed = formatTime(MAX_RECORDING_MS),
                    // Recording opens when the whole clip has played; stopping it early does not count.
                    enabled = !busy && (recording || listened),
                    caption = if (!listened && !recording && !busy) "Listen first" else null,
                )
            }
            if (!listened && state.step == Step.READY) {
                Text("Play the whole clip to unlock your answer.", style = Examelon.type.caption, color = c.inkMuted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
        }
        state.message?.let { Message(it) }
        state.result?.let { Feedback(it) }

        if (state.step == Step.RESULT) PrimaryButton("Next clip", { onIntent(ListenRepeatIntent.Next) })
        else ExButton("Skip clip", { onIntent(ListenRepeatIntent.Next) }, enabled = !busy)
    }
}

/** A problem to fix, with the same icon and word treatment as field errors, so it does not rely on color. */
@Composable
internal fun Message(text: String) {
    val c = Examelon.colors
    Row(
        Modifier.fillMaxWidth().background(c.dangerSoft, RoundedCornerShape(Radius.md)).padding(Space.s4).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        AlertMark(c.danger, Modifier.padding(top = 3.dp))
        Text(text, style = Examelon.type.body, color = c.ink)
    }
}

@Composable
private fun Feedback(r: AttemptResponse) {
    val c = Examelon.colors
    val (headline, tone) = when (r.rating) {
        Rating.EXCELLENT -> "Excellent" to c.success
        Rating.GOOD -> "Good job" to c.success
        Rating.ALMOST -> "Almost there" to c.warning
        Rating.RETRY -> "Try again" to c.danger
    }
    ExCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, padding = Space.s5) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            Text("${r.score}", style = Examelon.type.scoreXl, color = tone)
            Text("/ 100", style = Examelon.type.body, color = c.inkSubtle, modifier = Modifier.padding(bottom = Space.s2))
            Box(Modifier.weight(1f))
            ExamTag("${r.accent} accent")
        }
        Text(headline, style = Examelon.type.heading2, color = c.ink)
        WordChips(r.words)
        Text(
            if (r.transcript.isBlank()) "We didn't hear any words." else "We heard: \u201C${r.transcript}\u201D",
            style = Examelon.type.body, color = c.inkMuted,
        )
        if (r.extraWords > 0) {
            Text("${r.extraWords} extra ${if (r.extraWords == 1) "word" else "words"} not in the sentence.", style = Examelon.type.caption, color = c.inkSubtle)
        }
        Text("An estimate of how clearly you were understood, not an official exam score.", style = Examelon.type.caption, color = c.inkSubtle)
    }
}

/** The original sentence, word by word. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordChips(words: List<WordResult>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        words.forEach { w ->
            val feedback = when (w.status) {
                WordStatus.CORRECT -> WordFeedback.Correct
                WordStatus.CLOSE -> WordFeedback.Close
                WordStatus.WRONG -> WordFeedback.Wrong
                WordStatus.MISSED -> WordFeedback.Missed
            }
            WordChip(w.word, feedback, heard = w.heard)
        }
    }
}

/** m:ss, as the design system writes exercise times. */
internal fun formatTime(ms: Int): String = "${ms / 60_000}:" + (ms / 1000 % 60).toString().padStart(2, '0')
