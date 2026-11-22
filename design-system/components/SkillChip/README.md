# SkillChip

A pill that names one of the six skills, used as a filter, a selector and a label on cards.

**Provide:** an element with `ex-chip` plus `ex-chip-<skill>` (`listening`, `speaking`, `reading`, `writing`, `grammar`, `vocabulary`), the skill's icon from the Icons group as an `.ex-icon.ex-icon-sm` mask, and the skill name. For a toggle, use a `<button>` with `aria-pressed` and add `is-selected` when pressed.

- Unselected: the skill's `-soft` tint with the skill color as text. Selected: the solid skill color with `on-skill` text.
- Always show the icon and the name together; the color alone never identifies the skill.
- Order is always Listening, Speaking, Reading, Writing, Grammar, Vocabulary.
- Don't use skill colors for anything that is not that skill, and don't invent chips for task types (use `ExamTag`-style text for those).
