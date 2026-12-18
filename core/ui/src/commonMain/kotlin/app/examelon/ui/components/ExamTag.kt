package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** `ExamTag`: small outlined tag naming an exam. Information, never tappable. */
@Composable
fun ExamTag(text: String, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    Box(
        modifier
            .height(24.dp)
            .border(1.dp, c.borderStrong, RoundedCornerShape(Radius.sm))
            .padding(horizontal = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.inkMuted)
    }
}

/**
 * "Prepares for" and the exams a practice task helps with, as tags. A few are shown and the rest counted, so it stays
 * tidy on a phone. Shows nothing for an empty list. The learner's [target] exam, when it is one of them, comes first
 * as a "Target ·" tag.
 */
@Composable
fun PreparesFor(exams: List<String>, modifier: Modifier = Modifier, maxShown: Int = 4, target: String? = null) {
    if (exams.isEmpty()) return
    val targetShown = target?.takeIf { it in exams }
    val others = if (targetShown != null) exams - targetShown else exams
    val shown = others.take(if (targetShown != null) maxShown - 1 else maxShown)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.s1)) {
        Text("Prepares for", style = Examelon.type.caption, color = Examelon.colors.inkMuted)
        WrapRow(Space.s1) {
            if (targetShown != null) TargetExamTag(targetShown, prefixed = true)
            shown.forEach { ExamTag(it) }
            if (others.size > shown.size) ExamTag("+${others.size - shown.size}")
        }
    }
}

/**
 * Tags in rows that wrap, [gap] apart. Not a FlowRow: inside a [Grid] row (which sizes cards by their intrinsic height)
 * a FlowRow reports one row too few and its last row is cut off. This one reports the height it will really take.
 */
@Composable
private fun WrapRow(gap: Dp, content: @Composable () -> Unit) {
    val policy = remember(gap) { WrapPolicy(gap) }
    Layout(content, measurePolicy = policy)
}

private class WrapPolicy(private val gap: Dp) : MeasurePolicy {
    /** The top-left corner of each child and the total size, for children of [sizes] in rows at most [maxWidth] wide. */
    private fun arrange(sizes: List<IntSize>, maxWidth: Int, gapPx: Int): Pair<List<IntOffset>, IntSize> {
        var x = 0
        var y = 0
        var rowHeight = 0
        var width = 0
        val places = sizes.map { size ->
            if (x > 0 && x + size.width > maxWidth) { y += rowHeight + gapPx; x = 0; rowHeight = 0 }
            val at = IntOffset(x, y)
            x += size.width + gapPx
            rowHeight = maxOf(rowHeight, size.height)
            width = maxOf(width, x - gapPx)
            at
        }
        return places to IntSize(width, if (sizes.isEmpty()) 0 else y + rowHeight)
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val placeables = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val (places, size) = arrange(placeables.map { IntSize(it.width, it.height) }, constraints.maxWidth, gap.roundToPx())
        return layout(size.width.coerceIn(constraints.minWidth, constraints.maxWidth), size.height.coerceAtLeast(constraints.minHeight)) {
            placeables.forEachIndexed { i, p -> p.place(places[i]) }
        }
    }

    private fun IntrinsicMeasureScope.heightFor(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val sizes = measurables.map { val w = minOf(it.maxIntrinsicWidth(Int.MAX_VALUE), width); IntSize(w, it.minIntrinsicHeight(w)) }
        return arrange(sizes, width, gap.roundToPx()).second.height
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = heightFor(measurables, width)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = heightFor(measurables, width)
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        measurables.maxOfOrNull { it.minIntrinsicWidth(height) } ?: 0
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) =
        measurables.sumOf { it.maxIntrinsicWidth(height) } + gap.roundToPx() * (measurables.size - 1).coerceAtLeast(0)
}

/** The learner's target exam: `exam-soft` fill with `on-exam-soft` text. Prefix "Target ·" where several exams are listed. */
@Composable
fun TargetExamTag(text: String, modifier: Modifier = Modifier, prefixed: Boolean = false) {
    val c = Examelon.colors
    Box(
        modifier.height(24.dp).background(c.examSoft, RoundedCornerShape(Radius.sm)).padding(horizontal = Space.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (prefixed) "Target · $text" else text, style = Examelon.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.onExamSoft)
    }
}

@Preview
@Composable
private fun ExamTagPreview() = ThemesSideBySide {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) { ExamTag("TOEFL iBT"); ExamTag("PTE Academic"); TargetExamTag("IELTS Academic", prefixed = true) }
}
