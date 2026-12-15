package app.examelon.ui.components

import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Radius
import app.examelon.ui.theme.Space
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.examelon.ui.theme.surfacePressed

/** Rounded icon tile (`radius-md`): a skill's soft tint with its color, or `brand-soft` for navigation rows. */
@Composable
fun IconTile(background: Color, size: Dp = 40.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.size(size).background(background, RoundedCornerShape(Radius.md)), contentAlignment = Alignment.Center) { content() }
}

/** Tile for one skill, or two for a combined skill on a neutral `surface-sunken` tile. */
@Composable
fun SkillTile(skills: List<SkillKind>, modifier: Modifier = Modifier) {
    val c = Examelon.colors
    if (skills.size == 1) {
        IconTile(skills[0].soft(c), modifier = modifier) { ExIconView(skills[0].icon, skills[0].color(c)) }
    } else {
        IconTile(c.surfaceSunken, modifier = modifier) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { skills.forEach { ExIconView(it.icon, it.color(c), size = 16.dp) } }
        }
    }
}

/**
 * A row in a [ListGroup]: optional leading tile, a title with an optional description, and a trailing value, tag or
 * chevron. Give [onClick] to make it a button; the chevron then shows unless [chevron] is false.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
) {
    val c = Examelon.colors
    val source = remember { MutableInteractionSource() }
    val focused = source.keyboardFocused()
    val pressed by source.collectIsPressedAsState()
    // A row's parts share one line, so each needs a say in the width. A long value must never squeeze the title into a sliver (the title
    // then broke letter by letter): with a value, the title keeps what it needs up to 60% of the row, and the value takes the rest and wraps.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val titleMax = maxWidth * 0.6f
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick) else Modifier)
                .then(if (focused) Modifier.background(c.brandSoft) else if (pressed) Modifier.background(c.surfacePressed) else Modifier)
                .padding(horizontal = Space.s4, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            val titles: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    Text(title, style = Examelon.type.bodyStrong, color = c.ink)
                    if (description != null) Text(description, style = Examelon.type.caption, color = c.inkMuted)
                }
            }
            if (value != null) {
                titles(Modifier.widthIn(max = titleMax))
                Text(value, Modifier.weight(1f), style = Examelon.type.body, color = c.inkMuted, textAlign = TextAlign.End)
            } else {
                titles(Modifier.weight(1f))
            }
            trailing?.invoke()
            if (chevron) ExIconView(ExIcons.Chevron, c.inkSubtle, size = 20.dp)
        }
    }
}

/** Rows in one rounded container with hairline dividers, `radius-lg`, a 2dp outline and the solid bottom edge of an `ExCard`. */
@Composable
fun <T> ListGroup(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
    val c = Examelon.colors
    val shape = RoundedCornerShape(Radius.lg)
    Column(modifier.fillMaxWidth().tactile(c.border, false, true, shape).clip(shape).background(c.surface, shape).border(2.dp, c.border, shape)) {
        items.forEachIndexed { i, item ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
            row(item)
        }
    }
}

/** `heading-3` list header ("Get started", "Skills"). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = Examelon.type.heading3.copy(fontFamily = Examelon.type.heading2.fontFamily), color = Examelon.colors.ink)

@Preview
@Composable
private fun ListRowPreview() = ThemesSideBySide {
    SectionHeader("Skills")
    ListGroup(listOf(0, 1, 2, 3)) { i ->
        when (i) {
            0 -> ListRow("Listening", description = "Conversations, lectures, announcements", leading = { SkillTile(listOf(SkillKind.Listening)) }, onClick = {})
            1 -> ListRow("Listening & speaking", description = "Listen and repeat", leading = { SkillTile(listOf(SkillKind.Listening, SkillKind.Speaking)) }, onClick = {})
            2 -> ListRow("IELTS Academic", description = "4 skills · Band 0–9", trailing = { TargetExamTag("Target") }, onClick = {})
            else -> ListRow("Native language", value = "Portuguese")
        }
    }
}
