package app.examelon.listenrepeat

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.examelon.audio.rememberAudioPlayer
import app.examelon.audio.rememberAudioRecorder
import app.examelon.shared.api.AttemptResponse
import app.examelon.shared.api.ClipLength
import app.examelon.settings.UserSettings
import app.examelon.shared.api.FilterOptions
import app.examelon.storage.rememberKeyValueStore
import app.examelon.shared.api.Rating
import app.examelon.shared.api.WordResult
import app.examelon.shared.api.WordStatus
import app.examelon.ui.components.ExamTag
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space

@Composable
fun ListenRepeatScreen(settings: UserSettings, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val store = rememberKeyValueStore()
    val player = rememberAudioPlayer()
    val recorder = rememberAudioRecorder()
    val controller = remember { ListenRepeatController(scope, ListenRepeatApi(store), player, recorder, settings.defaultAccents) }
    LaunchedEffect(controller) { controller.load() }
    DisposableEffect(controller) { onDispose { controller.dispose() } }

    val c = Examelon.colors
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        // Wide windows get the filters as a permanent side panel; phones get a bottom sheet.
        val wide = maxWidth >= WideWidth
        Column(
            Modifier.widthIn(max = if (wide) 1000.dp else 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.s6),
            verticalArrangement = Arrangement.spacedBy(Space.s6),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                QuietAction("Back", onBack)
                if (controller.total > 0) {
                    Text("Clip ${controller.number} of ${controller.total}", style = Examelon.type.label, color = c.inkMuted)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                Text("Listen & repeat", style = Examelon.type.heading1, color = c.ink)
                Text("Listen, then say exactly what you heard.", style = Examelon.type.body, color = c.inkMuted)
            }
            if (wide) {
                var panelOpen by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s8), verticalAlignment = Alignment.Top) {
                    if (panelOpen) FilterSidebar(controller, Modifier.width(300.dp), onHide = { panelOpen = false })
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.s6),
                    ) {
                        // With the panel hidden, the exercise stays a readable column and the summary reopens it.
                        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s6)) {
                            if (!panelOpen && controller.options != null) {
                                FilterSummaryCard(controller, "Show") { panelOpen = true }
                            }
                            Exercise(controller)
                        }
                    }
                }
            } else {
                if (controller.step != Step.RECORDING && controller.step != Step.SCORING) FilterPanel(controller)
                Exercise(controller)
            }
        }
    }
}

@Composable
private fun Exercise(controller: ListenRepeatController) {
    val c = Examelon.colors
    when (controller.step) {
        Step.NO_MATCH -> Column(verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            Message("No clips match these filters.")
            QuietAction("Clear filters", controller::clearFilters)
        }
        Step.LOADING -> Box(Modifier.fillMaxWidth().padding(Space.s10), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = c.brand)
        }
        Step.LOAD_FAILED -> Column(verticalArrangement = Arrangement.spacedBy(Space.s4)) {
            Message(controller.message ?: "Couldn't load the exercise.")
            PrimaryButton("Try again", controller::load)
        }
        else -> Practice(controller)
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
private fun FilterSidebar(controller: ListenRepeatController, modifier: Modifier = Modifier, onHide: () -> Unit) {
    val options = controller.options ?: return
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.lg)
    Column(
        modifier.background(c.surface, shape).border(1.dp, c.border, shape).padding(Space.s5),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Filters", style = Examelon.type.heading3, color = c.ink)
            QuietAction("Hide", onHide)
        }
        FilterChoices(controller, options, enabled = controller.step != Step.RECORDING && controller.step != Step.SCORING)
    }
}

/** What is selected, as one line, and a button to change it. */
@Composable
private fun FilterSummaryCard(controller: ListenRepeatController, action: String, onClick: () -> Unit) {
    val c = Examelon.colors
    val accentSummary = when (controller.accents.size) {
        0 -> "All accents"
        1 -> controller.accents.first()
        else -> "${controller.accents.size} accents"
    }
    val lengthSummary = when (controller.lengths.size) {
        0 -> "Any length"
        else -> controller.lengths.sorted().joinToString(", ") { it.name.lowercase().replaceFirstChar(Char::uppercase) }
    }
    Row(
        Modifier.fillMaxWidth()
            .background(c.surface, RoundedCornerShape(Radius.lg)).border(1.dp, c.border, RoundedCornerShape(Radius.lg))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.s5, vertical = Space.s3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Filters", style = Examelon.type.bodyStrong, color = c.ink)
            Text("$accentSummary \u00B7 $lengthSummary", style = Examelon.type.caption, color = c.inkMuted)
        }
        Text(action, style = Examelon.type.label, color = c.brand)
    }
}

/** Phones and narrow windows: a summary card that opens a bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterPanel(controller: ListenRepeatController) {
    val options = controller.options ?: return
    val c = Examelon.colors
    var open by remember { mutableStateOf(false) }
    FilterSummaryCard(controller, "Edit") { open = true }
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
                FilterChoices(controller, options)
                PrimaryButton("Done", { open = false })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChoices(controller: ListenRepeatController, options: FilterOptions, enabled: Boolean = true) {
    val c = Examelon.colors
    Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Text("Accent", style = Examelon.type.label, color = c.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            options.accents.forEach { a ->
                FilterChip("${a.name} (${a.count})", a.name in controller.accents, enabled) { controller.toggleAccent(a.name) }
            }
        }
        Text("Sentence length", style = Examelon.type.label, color = c.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            options.lengths.forEach { l ->
                FilterChip("${l.length.label()} (${l.count})", l.length in controller.lengths, enabled) { controller.toggleLength(l.length) }
            }
        }
        if (controller.accents.isNotEmpty() || controller.lengths.isNotEmpty()) {
            QuietAction("Clear filters", controller::clearFilters, enabled = enabled)
        }
    }
}

/** A toggle. The check mark and fill both show it is on, so color is never the only signal. */
@Composable
internal fun FilterChip(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.md)
    Box(
        Modifier
            .defaultMinSize(minHeight = 40.dp)
            .background(if (selected) c.brand else c.surface, shape)
            .border(1.dp, if (selected) c.brand else c.borderStrong, shape)
            .alpha(if (enabled) 1f else 0.5f)
            .selectable(selected = selected, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = Space.s3, vertical = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (selected) "\u2713 $text" else text, style = Examelon.type.label, color = if (selected) c.onBrand else c.ink)
    }
}

@Composable
private fun Practice(controller: ListenRepeatController) {
    val c = Examelon.colors
    val busy = controller.step == Step.SCORING
    val recording = controller.step == Step.RECORDING

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s8)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s10), verticalAlignment = Alignment.Top) {
            RoundAction(
                label = if (controller.player.isPlaying) "Stop" else if (controller.hasListened) "Listen again" else "Listen",
                description = if (controller.player.isPlaying) "Stop the audio" else "Play the audio",
                size = 88.dp,
                fill = c.brand,
                content = c.onBrand,
                enabled = !recording && !busy,
                onClick = controller::play,
            ) { color -> if (controller.player.isPlaying) StopIcon(color) else PlayIcon(color) }

            RoundAction(
                label = when {
                    recording -> "${formatTime(controller.elapsedMs)} / ${formatTime(MAX_RECORDING_MS)}"
                    busy -> "Checking…"
                    controller.step == Step.RESULT -> "Record again"
                    else -> "Tap to answer"
                },
                description = if (recording) "Stop recording" else "Start recording",
                size = 88.dp,
                fill = if (recording) c.danger else c.brand,
                content = if (recording) c.onDanger else c.onBrand,
                halo = if (recording) c.dangerSoft else null,
                labelColor = if (recording) c.danger else c.inkMuted,
                enabled = !busy && (recording || controller.hasListened),
                loading = busy,
                onClick = { if (recording) controller.stopRecording() else controller.startRecording() },
            ) { color -> if (recording) StopIcon(color) else MicIcon(color) }
        }

        if (!controller.hasListened && controller.step == Step.READY) {
            Text("Press Listen first.", style = Examelon.type.caption, color = c.inkSubtle)
        }
        controller.message?.let { Message(it) }
        controller.result?.let { Feedback(it) }

        PrimaryButton(
            text = if (controller.step == Step.RESULT) "Next" else "Skip",
            onClick = controller::next,
            enabled = !busy,
        )
    }
}

@Composable
private fun Message(text: String) {
    val c = Examelon.colors
    Box(Modifier.fillMaxWidth().background(c.dangerSoft, RoundedCornerShape(Radius.md)).padding(Space.s4)) {
        Text(text, style = Examelon.type.body, color = c.ink)
    }
}

@Composable
private fun Feedback(r: AttemptResponse) {
    val c = Examelon.colors
    val (headline, tone) = when (r.rating) {
        Rating.EXCELLENT -> "Excellent!" to c.success
        Rating.GOOD -> "Good job" to c.success
        Rating.ALMOST -> "Almost there" to c.inkMuted
        Rating.RETRY -> "Try again" to c.danger
    }
    Column(
        Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(Radius.lg)).border(1.dp, c.border, RoundedCornerShape(Radius.lg)).padding(Space.s5),
        verticalArrangement = Arrangement.spacedBy(Space.s4),
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.s3)) {
            Text("${r.score}", style = Examelon.type.displayL, color = tone)
            Text("/ 100", style = Examelon.type.body, color = c.inkSubtle, modifier = Modifier.padding(bottom = Space.s2))
            Box(Modifier.weight(1f))
            ExamTag("${r.accent} accent")
        }
        Text(headline, style = Examelon.type.heading2, color = c.ink)
        WordChips(r.words)
        Text(
            if (r.transcript.isBlank()) "We didn't hear any words." else "We heard: “${r.transcript}”",
            style = Examelon.type.body, color = c.inkMuted,
        )
        if (r.extraWords > 0) {
            Text("${r.extraWords} extra ${if (r.extraWords == 1) "word" else "words"} not in the sentence.", style = Examelon.type.caption, color = c.inkSubtle)
        }
        Text("An estimate of how clearly you were understood, not an official exam score.", style = Examelon.type.caption, color = c.inkSubtle)
    }
}

/** The original sentence, word by word. Status is shown with fill and text style, not color alone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordChips(words: List<WordResult>) {
    val c = Examelon.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        words.forEach { w ->
            val fill = when (w.status) {
                WordStatus.CORRECT -> c.successSoft
                WordStatus.CLOSE -> c.brandSoft
                WordStatus.WRONG, WordStatus.MISSED -> c.dangerSoft
            }
            val description = when (w.status) {
                WordStatus.CORRECT -> "${w.word}, correct"
                WordStatus.CLOSE -> "${w.word}, close, you said ${w.heard}"
                WordStatus.WRONG -> "${w.word}, wrong, you said ${w.heard}"
                WordStatus.MISSED -> "${w.word}, missed"
            }
            Column(Modifier.semantics { contentDescription = description }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    w.word,
                    style = if (w.status == WordStatus.CORRECT) Examelon.type.body else Examelon.type.bodyStrong,
                    color = c.ink,
                    textDecoration = if (w.status == WordStatus.MISSED) TextDecoration.LineThrough else if (w.status == WordStatus.WRONG) TextDecoration.Underline else null,
                    modifier = Modifier.background(fill, RoundedCornerShape(Radius.sm)).padding(horizontal = Space.s2, vertical = Space.s1),
                )
                if (w.heard != null) Text(w.heard!!, style = Examelon.type.caption, color = c.inkSubtle, textAlign = TextAlign.Center)
            }
        }
    }
}

private fun formatTime(ms: Int): String = "0:" + (ms / 1000).toString().padStart(2, '0')

/** A round action with a caption underneath. Recording adds a soft halo and swaps to the danger color. */
@Composable
private fun RoundAction(
    label: String,
    description: String,
    size: androidx.compose.ui.unit.Dp,
    fill: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    halo: Color? = null,
    labelColor: Color = Examelon.colors.inkMuted,
    loading: Boolean = false,
    icon: @Composable (Color) -> Unit,
) {
    val c = Examelon.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        Box(Modifier.size(size + 16.dp), contentAlignment = Alignment.Center) {
            if (halo != null) Box(Modifier.size(size + 16.dp).background(halo, CircleShape))
            Box(
                Modifier.size(size)
                    .background(if (enabled || loading) fill else c.surfaceSunken, CircleShape)
                    .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                if (loading) CircularProgressIndicator(Modifier.size(28.dp), color = content, strokeWidth = 3.dp)
                else icon(if (enabled) content else c.inkSubtle)
            }
        }
        Text(label, style = Examelon.type.label, color = labelColor, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PlayIcon(color: Color) = Canvas(Modifier.size(32.dp)) {
    val path = Path().apply {
        moveTo(size.width * 0.28f, size.height * 0.15f)
        lineTo(size.width * 0.88f, size.height * 0.5f)
        lineTo(size.width * 0.28f, size.height * 0.85f)
        close()
    }
    drawPath(path, color)
}

@Composable
private fun StopIcon(color: Color) = Canvas(Modifier.size(28.dp)) {
    drawRoundRect(color, cornerRadius = CornerRadius(4.dp.toPx()))
}

@Composable
private fun MicIcon(color: Color) = Canvas(Modifier.size(32.dp)) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
    drawRoundRect(color, Offset(w * 0.35f, h * 0.06f), Size(w * 0.30f, h * 0.52f), CornerRadius(w * 0.15f))
    drawArc(color, 0f, 180f, false, Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.52f), style = stroke)
    drawLine(color, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.92f), stroke.width, StrokeCap.Round)
    drawLine(color, Offset(w * 0.34f, h * 0.92f), Offset(w * 0.66f, h * 0.92f), stroke.width, StrokeCap.Round)
}
