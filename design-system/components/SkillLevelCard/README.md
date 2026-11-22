# SkillLevelCard

A card that shows one skill's current level, its status and the evidence behind it, used on the Progress tab and in the PDF report.

**Provide:** an `ex-card ex-skillcard` containing, in order: an icon tile (`ex-skillcard-tile` with the skill's `-soft` background and skill color, holding the skill icon), the skill name as `h3` with one status line in `p`, and a `LevelBadge`. While provisional, add an `ex-skillcard-meter` row: an `ex-track` progress bar filled with the skill color, plus a line saying how much evidence is left and the count (`4/6`).

- Status lines: "Established · 22 exercises", "Provisional · 4 of 6 responses", "Needs update · last practiced 45 days ago", "Not assessed".
- Show the six cards in the fixed skill order. The overall level sits above them as a larger card with `ex-level-lg`.
- The progress bar has `role="progressbar"` with its values and a label.
- Don't show percentages of "fluency" or any score the scoring rules don't produce.
