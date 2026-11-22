# Button

Buttons start an action; use one `ex-btn-primary` per screen for the thing the screen is for.

**Provide:** a `<button>` (or `<a>` for navigation) with `ex-btn` plus one variant class, and a verb-first label of three words or fewer. Add an `.ex-icon` before the label only when the icon adds meaning (the timer on "Start mock test").

| Variant | Class | Use |
| --- | --- | --- |
| Primary | `ex-btn-primary` | The main action: "Start practice", "Submit answer", "Continue". `brand` fill, `on-brand` text. |
| Secondary | `ex-btn-secondary` | A real alternative next to the primary: "Review answers". `surface` with `border-strong`. |
| Quiet | `ex-btn-quiet` | Low-stakes or escape actions: "Skip for now", "Cancel". Brand-colored text, no fill. |
| Exam | `ex-btn-exam` | Only to enter or continue a timed mock test. `exam` fill, `on-exam` text. |

- Height is `size-tap` (48px) and corners `radius-md`. On exercise screens the primary button is full width (`ex-btn-block`) and pinned to the bottom.
- Disabled (`disabled` attribute) shows `surface-sunken` with `ink-subtle`. Prefer explaining why over disabling: "Choose an answer to continue".
- Focus shows the `focus-ring` outline with a 2px offset.
- Don't put two primary buttons side by side, and don't use the exam variant outside exam mode.
