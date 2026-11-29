package app.examelon.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.ui.tooling.preview.Preview

/**
 * One skill's level, status and evidence. While provisional pass [evidence] (have, needed) to show the meter,
 * and pass the badge as [badge] (a `LevelBadge` or `ProvisionalBadge`; omit for "Not assessed").
 */
@Composable
fun SkillLevelCard(
    skill: SkillKind,
    status: String,
    modifier: Modifier = Modifier,
    badge: (@Composable () -> Unit)? = null,
    evidence: Pair<Int, Int>? = null,
    evidenceNote: String? = null,
) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.lg)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(1.dp, shape, ambientColor = c.shadowKey.copy(alpha = 0.08f), spotColor = c.shadowKey.copy(alpha = 0.08f))
            .background(c.surface, shape)
            .border(1.dp, c.border, shape)
            .padding(Space.s4),
        verticalArrangement = Arrangement.spacedBy(Space.s3),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s3), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(skill.soft(c), RoundedCornerShape(Radius.md)), contentAlignment = Alignment.Center) {
                ExIconView(skill.icon, skill.color(c))
            }
            Column(Modifier.weight(1f)) {
                Text(skill.label, style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = c.ink)
                Text(status, style = Examelon.type.caption, color = c.inkMuted, modifier = Modifier.padding(top = 2.dp))
            }
            badge?.invoke()
        }
        if (evidence != null) {
            val (have, need) = evidence
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ProgressTrack(have.toFloat() / need, skill.color(c), "${skill.label} evidence", have, need)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(evidenceNote ?: "${need - have} more to confirm", style = Examelon.type.caption, color = c.inkMuted)
                    Text("$have/$need", style = Examelon.type.caption, color = c.inkMuted)
                }
            }
        }
    }
}

@Preview
@Composable
private fun SkillLevelCardPreview() = ThemesSideBySide {
        SkillLevelCard(SkillKind.Listening, "Established · 22 exercises", badge = { LevelBadge("B2", Examelon.colors.levelB2, Examelon.colors.onLevelB2) })
        SkillLevelCard(SkillKind.Speaking, "Provisional · 4 of 6 responses", badge = { ProvisionalBadge("B1") }, evidence = 4 to 6, evidenceNote = "2 more responses to confirm")
        SkillLevelCard(SkillKind.Writing, "Not assessed")
}
