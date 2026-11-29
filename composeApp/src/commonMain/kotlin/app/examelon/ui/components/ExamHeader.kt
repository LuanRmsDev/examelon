package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space
import androidx.compose.ui.tooling.preview.Preview

/**
 * Navy header for a timed mock test. Exam mode only. [timerLow] turns the timer `sun` (under 5 minutes left) and is
 * announced once as a polite live region. [done] is how many question steps are filled.
 */
@Composable
fun ExamHeader(
    title: String,
    subtitle: String,
    time: String,
    total: Int,
    done: Int,
    modifier: Modifier = Modifier,
    timerLow: Boolean = false,
) {
    val c = Examelon.colors
    Column(
        modifier.fillMaxWidth().background(c.exam).padding(start = Space.s4, end = Space.s4, top = Space.s3, bottom = Space.s4),
        verticalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s4), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = c.onExam, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = Examelon.type.caption, color = c.onExam, modifier = Modifier.padding(top = 2.dp))
            }
            Row(
                Modifier
                    .height(32.dp)
                    .background(if (timerLow) c.sun else c.examRaised, CircleShape)
                    .padding(horizontal = Space.s3)
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (timerLow) "$time left, running low" else "$time left"
                        if (timerLow) liveRegion = LiveRegionMode.Polite
                    },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tint = if (timerLow) c.onSun else c.onExam
                ExIconView(ExIcons.ExamTimer, tint, size = 16.dp)
                Text(time, style = Examelon.type.heading2.copy(fontSize = 15.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = tint)
            }
        }
        Row(Modifier.fillMaxWidth().semantics { contentDescription = "$done of $total questions answered" }, horizontalArrangement = Arrangement.spacedBy(Space.s1)) {
            repeat(total) { i ->
                Box(Modifier.weight(1f).height(4.dp).background(if (i < done) c.onExam else c.examTrack, CircleShape))
            }
        }
    }
}

@Preview
@Composable
private fun ExamHeaderPreview() = ThemesSideBySide {
        ExamHeader("Reading · Question 7 of 20", "IELTS Academic · Reading", "42:10", total = 20, done = 6)
        ExamHeader("Reading · Question 18 of 20", "IELTS Academic · Reading", "04:12", total = 20, done = 17, timerLow = true)
}
