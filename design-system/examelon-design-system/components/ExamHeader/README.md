# ExamHeader

The navy header that replaces the normal app header during a mock test, with the section, the question count, the timer and question steps.

**Provide:** a `<header class="ex-examhead">` with a title (`ex-examhead-title`: "Reading · Question 7 of 20"), a subtitle (`ex-examhead-sub`: exam and section), an `ex-timer` (timer icon plus mm:ss), and an `ex-steps` row with one `<span>` per question, `is-done` on answered ones.

- Exam mode only: navy (`exam`) means the answers count toward a simulated result.
- Add `is-low` to the timer under 5 minutes left (under 1 minute for sections shorter than 10 minutes): it turns `sun` with `on-sun`. Announce the change once to screen readers.
- The timer uses tabular numerals so it doesn't jitter. Never hide the timer, but allow a "hide timer" toggle if the real exam allows it.
- Keep the header flush to the top of the screen on mobile (corners only on wider layouts).
