package app.examelon.ui.exercise

import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ItemReview
import app.examelon.shared.exercise.ExerciseAnswers
import app.examelon.shared.exercise.slotCount
import app.examelon.shared.scoring.WritingScoring
import app.examelon.ui.components.AnswerOption
import app.examelon.ui.components.ExCard
import app.examelon.ui.components.ExTextField
import app.examelon.ui.components.OptionState
import app.examelon.ui.components.PrimaryButton
import app.examelon.ui.components.RemoteImage
import app.examelon.ui.components.tactile
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.SizeTap
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * One question to answer. [passage] is the set's text, which a Highlight question selects words from. [marked] is the right option ids
 * of a choice already marked (the choices then show right and wrong, and cannot change).
 */
@Composable
fun ItemBlock(
    item: ExerciseItem, answer: List<String>, actions: ItemActions, onPlay: (String) -> Unit, modifier: Modifier = Modifier,
    passage: String? = null, marked: List<String>? = null,
) {
    val c = Examelon.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s3)) {
        // A select-words question's prompt is the text itself, shown as words to tap.
        if (item.engine != ExerciseEngine.SELECT_WORDS) Text(item.prompt, style = Examelon.type.heading3, color = c.ink)
        item.imageUrl?.let { RemoteImage(it, item.imageAlt.orEmpty()) }
        item.audioUrl?.let { url -> PrimaryButton("Play the audio", { onPlay(url) }, Modifier.fillMaxWidth()) }
        if (item.engine == ExerciseEngine.MULTIPLE_CHOICE && item.selectCount > 1) {
            Text("Choose ${item.selectCount} answers.", style = Examelon.type.caption, color = c.inkMuted)
        }
        when (item.engine) {
            ExerciseEngine.MULTIPLE_CHOICE, ExerciseEngine.TRUE_FALSE_NG ->
                item.options.forEachIndexed { i, o ->
                    val state = when {
                        marked != null && o.id in marked -> OptionState.Correct
                        marked != null && o.id in answer -> OptionState.Incorrect
                        o.id in answer -> OptionState.Selected
                        else -> OptionState.Default
                    }
                    AnswerOption(KEYS.getOrNull(i)?.toString() ?: "•", o.text, state, { if (marked == null) actions.choose(item, o.id) })
                }
            ExerciseEngine.FILL_BLANKS ->
                repeat(item.slotCount) { i ->
                    ExTextField(answer.getOrNull(i).orEmpty(), { actions.setSlot(item, i, it) }, item.slotLabels.getOrNull(i) ?: "Your answer")
                }
            ExerciseEngine.MATCHING ->
                repeat(item.slotCount) { i ->
                    Text(item.slotLabels.getOrNull(i).orEmpty(), style = Examelon.type.label, color = c.ink)
                    item.options.forEachIndexed { k, o ->
                        AnswerOption(KEYS.getOrNull(k)?.toString() ?: "•", o.text, if (answer.getOrNull(i) == o.id) OptionState.Selected else OptionState.Default, { actions.setSlot(item, i, o.id) })
                    }
                }
            ExerciseEngine.ORDERING -> Ordering(item, answer, actions)
            ExerciseEngine.DICTATION -> ExTextField(answer.firstOrNull().orEmpty(), { actions.setSlot(item, 0, it) }, "Type what you hear", minLines = 3)
            ExerciseEngine.WRITTEN_RESPONSE -> Writing(item, answer.firstOrNull().orEmpty()) { actions.setSlot(item, 0, it) }
            ExerciseEngine.HIGHLIGHT -> Highlight(passage.orEmpty(), answer) { first, last ->
                val chosen = if (first < 0) emptyList() else ExerciseAnswers.highlight(passage.orEmpty(), first, last)
                actions.setSlot(item, 0, chosen.getOrElse(0) { "" })
                actions.setSlot(item, 1, chosen.getOrElse(1) { "" })
            }
            ExerciseEngine.SELECT_WORDS -> SelectWords(item.prompt, answer) { i -> actions.choose(item, i.toString()) }
        }
    }
}

private const val KEYS = "ABCDEFGH"

/** What the learner can do to an item, as callbacks: the screen that shows the item turns them into its own intents. */
class ItemActions(
    val choose: (item: ExerciseItem, optionId: String) -> Unit,
    val setSlot: (item: ExerciseItem, slot: Int, text: String) -> Unit,
    val addPiece: (item: ExerciseItem, optionId: String) -> Unit,
    val removePiece: (item: ExerciseItem, optionId: String) -> Unit,
)

/** A text area with a word counter that turns green inside the asked range. */
@Composable
private fun Writing(item: ExerciseItem, text: String, onChange: (String) -> Unit) {
    val c = Examelon.colors
    val words = WritingScoring.wordCount(text)
    val inRange = words >= item.minWords && (item.maxWords == 0 || words <= item.maxWords)
    when {
        item.minWords > 0 && item.maxWords > 0 -> "Write ${item.minWords} to ${item.maxWords} words."
        item.minWords > 0 -> "Write at least ${item.minWords} words."
        item.maxWords > 0 -> "Write up to ${item.maxWords} words."
        else -> null
    }?.let { Text(it, style = Examelon.type.caption, color = c.inkMuted) }
    ExTextField(text, onChange, "Your text", minLines = 10)
    Text("$words words", style = Examelon.type.label, color = if (inRange) c.success else c.inkMuted)
}

/** The order so far, then the pieces still to place: tap a piece to add it, tap it in the order to take it back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ordering(item: ExerciseItem, answer: List<String>, actions: ItemActions) {
    val c = Examelon.colors
    // Pieces that are all whole sentences (two or more, each ending in . ! or ?) make a text to put in order, not a sentence.
    val whole = item.options.size > 1 && item.options.all { it.text.trimEnd().lastOrNull() in setOf('.', '!', '?') }
    Text(if (whole) "Your order" else "Your sentence", style = Examelon.type.label, color = c.ink)
    FlowRow(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).background(c.surfaceSunken, RoundedCornerShape(Radius.md)).padding(Space.s2),
        horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2),
    ) {
        answer.forEach { id ->
            val text = item.options.firstOrNull { it.id == id }?.text ?: return@forEach
            Piece(text, selected = true) { actions.removePiece(item, id) }
        }
    }
    Text("Pieces", style = Examelon.type.label, color = c.ink)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        item.options.filter { it.id !in answer }.forEach { o -> Piece(o.text, selected = false) { actions.addPiece(item, o.id) } }
    }
}

/**
 * The passage as words to tap. The first tap selects a word; a tap on another word stretches the selection to it; a tap inside the
 * selection clears it. The selected words are the answer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Highlight(passage: String, answer: List<String>, onSelect: (first: Int, last: Int) -> Unit) {
    val c = Examelon.colors
    val words = remember(passage) { ExerciseAnswers.passageWords(passage) }
    val range = ExerciseAnswers.highlightRange(answer)
    Text("Tap the first and the last word of your answer in the passage. Tap the selection to clear it.", style = Examelon.type.caption, color = c.inkMuted)
    FlowRow(
        Modifier.fillMaxWidth().background(c.surfaceSunken, RoundedCornerShape(Radius.md)).padding(Space.s3),
        // Words sit about a space apart (the padding of each word plus 1 dp), so the passage still reads as text.
        horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(Space.s1),
    ) {
        words.forEachIndexed { i, w ->
            val selected = range != null && i in range
            Text(
                w,
                Modifier
                    .background(if (selected) c.brandSoft else Color.Transparent, RoundedCornerShape(Radius.sm))
                    .clickable(role = Role.Button) {
                        when {
                            range == null -> onSelect(i, i)
                            i in range -> onSelect(-1, -1)
                            else -> onSelect(minOf(range.first, i), maxOf(range.last, i))
                        }
                    }
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                style = Examelon.type.body, color = if (selected) c.onBrandSoft else c.ink,
            )
        }
    }
    answer.firstOrNull()?.takeIf { it.isNotBlank() }?.let { Text("Your answer: $it", style = Examelon.type.bodyStrong, color = c.ink) }
}

/** Tap any words of the text; tap again to take one away. [answer] holds the positions of the tapped words. */
@Composable
private fun SelectWords(text: String, answer: List<String>, onTap: (Int) -> Unit) {
    val c = Examelon.colors
    val words = remember(text) { ExerciseAnswers.passageWords(text) }
    Text("Tap each word that is different from what you hear. Tap it again to take it away.", style = Examelon.type.caption, color = c.inkMuted)
    FlowRow(
        Modifier.fillMaxWidth().background(c.surfaceSunken, RoundedCornerShape(Radius.md)).padding(Space.s3),
        horizontalArrangement = Arrangement.spacedBy(1.dp), verticalArrangement = Arrangement.spacedBy(Space.s1),
    ) {
        words.forEachIndexed { i, w ->
            val selected = i.toString() in answer
            Text(
                w,
                Modifier
                    .background(if (selected) c.brandSoft else Color.Transparent, RoundedCornerShape(Radius.sm))
                    .clickable(role = Role.Checkbox) { onTap(i) }
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                style = Examelon.type.body, color = if (selected) c.onBrandSoft else c.ink,
            )
        }
    }
    if (answer.isNotEmpty()) Text("Selected: ${ExerciseAnswers.selectedWords(text, answer)}", style = Examelon.type.bodyStrong, color = c.ink)
}

@Composable
private fun Piece(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = Examelon.colors
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(Radius.md)
    Text(
        text,
        Modifier
            .defaultMinSize(minHeight = SizeTap)
            .tactile(if (selected) c.brand else c.borderStrong, pressed, true, shape, 3.dp)
            .background(if (selected) c.brandSoft else c.surface, shape)
            .border(1.dp, if (selected) c.brand else c.borderStrong, shape)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s3, vertical = Space.s2),
        style = Examelon.type.body, color = c.ink,
    )
}

// ───────────────────────────── the result ─────────────────────────────

@Composable
fun Review(number: Int, item: ExerciseItem, review: ItemReview, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    val written = item.engine == ExerciseEngine.WRITTEN_RESPONSE
    val given = ExerciseAnswers.describe(item, review.answer).ifBlank { "No answer" }
    ExCard(modifier, spacing = Space.s4) {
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
