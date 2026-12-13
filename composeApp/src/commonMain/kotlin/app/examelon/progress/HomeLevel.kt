package app.examelon.progress

import app.examelon.placement.cefrName
import app.examelon.placement.skillKindOf
import app.examelon.screens.Placement
import app.examelon.shared.api.LevelSnapshot

/** What Home's level card shows for a learner's latest level. Skills the server has no level for are left out, not shown as zero. */
fun LevelSnapshot.toPlacement(): Placement = Placement(
    overall = overall.cefr,
    overallName = cefrName(overall.cefr),
    source = "Placement test",
    levels = skills.mapNotNull { s -> skillKindOf(s.skill)?.let { it to s.cefr } },
)
