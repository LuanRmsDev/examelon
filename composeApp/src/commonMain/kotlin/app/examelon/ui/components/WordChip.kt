package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space

enum class WordFeedback { Correct, Close, Wrong, Missed }

/**
 * One word of the sentence with how it was said. Like `AnswerOption`, status never rests on color: correct is a solid
 * outline with a check, close a solid `warning` outline, wrong and missed a dashed outline with a cross, and missed is
 * struck through. What the learner said shows under a close or wrong word.
 */
@Composable
fun WordChip(word: String, feedback: WordFeedback, modifier: Modifier = Modifier, heard: String? = null) {
    val c = Examelon.colors
    val (fill, outline) = when (feedback) {
        WordFeedback.Correct -> c.successSoft to c.success
        WordFeedback.Close -> c.warningSoft to c.warning
        WordFeedback.Wrong, WordFeedback.Missed -> c.dangerSoft to c.danger
    }
    val marker = when (feedback) { WordFeedback.Correct -> ExIcons.Check; WordFeedback.Wrong, WordFeedback.Missed -> ExIcons.Close; WordFeedback.Close -> null }
    val said = when (feedback) {
        WordFeedback.Correct -> "correct"
        WordFeedback.Close -> "close, you said ${heard ?: "something else"}"
        WordFeedback.Wrong -> "wrong, you said ${heard ?: "something else"}"
        WordFeedback.Missed -> "missed"
    }
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$word, $said" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier
                .background(fill, RoundedCornerShape(Radius.sm))
                .drawBehind {
                    val w = 1.5.dp.toPx()
                    drawRoundRect(
                        outline,
                        Offset(w / 2, w / 2),
                        Size(size.width - w, size.height - w),
                        CornerRadius(Radius.sm.toPx()),
                        style = Stroke(w, pathEffect = if (feedback == WordFeedback.Wrong || feedback == WordFeedback.Missed) PathEffect.dashPathEffect(floatArrayOf(8f, 5f)) else null),
                    )
                }
                .padding(horizontal = Space.s2, vertical = Space.s1),
            horizontalArrangement = Arrangement.spacedBy(Space.s1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (marker != null) ExIconView(marker, outline, size = 14.dp, strokeWidth = 2.5f)
            Text(
                word,
                style = if (feedback == WordFeedback.Correct) Examelon.type.body else Examelon.type.bodyStrong,
                color = Examelon.colors.ink,
                textDecoration = if (feedback == WordFeedback.Missed) TextDecoration.LineThrough else null,
            )
        }
        if (heard != null) Text(heard, Modifier.clearAndSetSemantics {}, style = Examelon.type.caption, color = Examelon.colors.inkSubtle, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Preview
@Composable
private fun WordChipPreview() = ThemesSideBySide {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
        WordChip("The", WordFeedback.Correct)
        WordChip("committee", WordFeedback.Close, heard = "comity")
        WordChip("announce", WordFeedback.Wrong, heard = "enounce")
        WordChip("decision", WordFeedback.Missed)
    }
}
