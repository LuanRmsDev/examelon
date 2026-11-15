# AnswerOption

One choice in a multiple-choice question, with default, selected, correct and incorrect states.

**Provide:** a `<button class="ex-option">` containing `ex-option-key` (the letter A–D) and `ex-option-text` (the answer). Add `is-selected` with `aria-pressed="true"` when chosen. After the answer is checked, render the right option as `is-correct` with ✓ in the key and the note "Correct", and a wrong choice as `is-incorrect` with ✕ and the note "Your answer".

- Options stack with `space-3` between them, full width, minimum height 56px, `radius-md`.
- Correct and incorrect never rely on color: correct has a solid outline and a filled ✓ marker, incorrect a dashed outline, an outlined ✕ marker and struck-through text, and both carry a word.
- In exam mode, never reveal correct or incorrect until the section ends; only `is-selected` is used.
- Keep option text to one or two lines; long passages belong above the question, not in options.
