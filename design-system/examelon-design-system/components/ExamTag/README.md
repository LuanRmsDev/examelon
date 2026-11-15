# ExamTag

A small outlined tag that says which exams an exercise or task type appears in.

**Provide:** a `<span class="ex-tag">` with the exam's name exactly as its owner writes it (TOEFL iBT, IELTS Academic, Cambridge C1, TOEIC L&R, DET, PTE Academic, SVAR). Add `ex-tag-target` to the tag for the learner's target exam, and prefix it with "Target ·" on screens that list several exams.

- Tags are information, not buttons: they are never tappable on their own.
- Show at most three tags on a card, then "+2"; the full list goes on the detail screen.
- Corners `radius-sm`, text `label` size in `ink-muted` on a `border-strong` outline; the target tag uses `exam-soft` with `on-exam-soft`.
- Don't use exam logos or brand colors of the exam owners.
