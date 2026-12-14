package app.examelon.screens

import app.examelon.shared.api.LevelSnapshot
import app.examelon.ui.components.cefrName
import app.examelon.ui.components.skillKindOf

/** What Home's level card shows for a learner's latest level. Skills the server has no level for are left out, not shown as zero. */
fun LevelSnapshot.toPlacement(): Placement = Placement(
    overall = overall.cefr,
    overallName = cefrName(overall.cefr),
    source = "Placement test",
    levels = skills.mapNotNull { s -> skillKindOf(s.skill)?.let { it to s.cefr } },
)
