# RecordButton

The round button that records a spoken answer, with ready, recording and recorded states.

**Provide:** an `ex-record` wrapper holding an `ex-record-btn` button (72px, `size-record`) and a one-line caption. Ready: the speaking icon on `brand`, caption "Tap to answer". Recording: add `is-recording` on the wrapper, put an `ex-record-stop` square in the button and show elapsed and allowed time ("0:23 / 0:45", tabular numerals). Recorded: add `is-done`, caption "Record again".

- Give the button an `aria-label` that says what a tap does now ("Start recording", "Stop recording").
- Recording uses `danger` with `on-danger` and a `danger-soft` halo; the timer text turns `danger`. When reduce-motion is off the halo may pulse gently (1.2s), never faster.
- During a timed preparation phase, show the countdown in the caption and disable the button until it ends, unless the exam allows starting early.
- Don't auto-submit on stop in practice mode; let the learner listen back or record again.
