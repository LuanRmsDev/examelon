# Examelon design system

Examelon is an English exam-prep app for people who already speak English: one place to practise every skill, with an optional target exam (TOEFL iBT, IELTS, Cambridge, TOEIC, DET, PTE Academic, SVAR) that shapes the recommendations. The brand idea is the chameleon: the app adapts to whichever exam you face, and you change color as you grow. The system should feel like a calm, precise coach, encouraging but never hyped.

## Content fundamentals

- Write in English only, US spelling for interface copy. Exam content keeps the variety of its source (an IELTS passage may use British spelling).
- Speak to the learner as "you". Use "we" only for what Examelon does ("We estimate your level from your last 20 answers"). Never "I".
- Sentence case everywhere: buttons, titles, tabs, tags. Exam names are written exactly as their owners write them: TOEFL iBT, IELTS Academic, IELTS General Training, Cambridge C1 Advanced, TOEIC L&R, DET, PTE Academic, SVAR.
- Buttons start with a verb and stay at three words or fewer: "Start practice", "Start mock test", "Review answers", "Share as PDF".
- Feedback names one thing that worked and one thing to fix, in plain words: "Your linking words made the argument easy to follow. Your second example drifted from the question."
- Scores and levels are estimates, and copy says so: "Estimated band 7.0", "B1 · Provisional, 2 more responses to confirm". Never "official score", never "certified", never "guaranteed". Level statuses are exactly: Not assessed, Provisional, Established, Needs update.
- Numbers are numerals ("3 exercises", "45 seconds"). Times use m:ss in exercises and mm:ss in exam mode.
- No emoji, no exclamation marks in system copy, no streak guilt ("You missed a day" is out; "Pick up where you left off" is in).

## Visual foundations

### Color

- Screens sit on `canvas`; cards, sheets and answer options use `surface`; wells inside cards (progress tracks, the audio bed) use `surface-sunken`. Hairlines are `border`; anything a person operates gets `border-strong`.
- Text is `ink`, then `ink-muted` for descriptions, then `ink-subtle` for counters and timestamps. Each token's note names the grounds it passes 4.5:1 on, in both themes.
- `brand` (Examelon green) is for the one primary action on a screen, the active tab, links and the logo. Text on it is `on-brand`, never a literal white: in the dark theme `brand` lightens and `on-brand` turns dark.
- `sun` is celebration only: streaks, goals reached, the score reveal, the low-time warning in exam mode. It is a fill; text on it is `on-sun`. Never set `sun` as text on light grounds.
- `exam` (navy) appears only in exam mode, the timed mock test: its header, its start button, its summary card. Seeing navy means "this counts".
- Each skill owns one hue and its soft tint: `skill-listening`, `skill-speaking`, `skill-reading`, `skill-writing`, `skill-grammar`, `skill-vocabulary` (and their `-soft` versions). Use them for that skill's chip, icon tile and chart series, nowhere else. Text on a solid skill fill is `on-skill`.
- CEFR levels use the ramp `level-a1` to `level-c2`, from sun to deep green: the chameleon changing color as the learner grows. Text on a level fill is its `on-level-…` token. The ramp always comes with the level's name (A1…C2) on it, so it never carries meaning by color alone.
- Status: `success` (correct), `danger` (incorrect, errors), `warning` (provisional levels, low time), `info`. Each always comes with an icon or word as well as its color. Correct and incorrect differ in shape as well as hue: correct is a solid outline with a filled ✓ marker, incorrect is a dashed outline with an outlined ✕ marker and struck-through text. The two hues differ by only about 1.5:1 (light) and 2:1 (dark) in lightness, so never let color alone tell them apart.
- Keyboard focus is `focus-ring`: a solid 2px ring with a 2px gap in the ground color (`outline: 2px solid var(--focus-ring); outline-offset: 2px`). It holds at least 3:1 on `canvas`, `surface`, `surface-sunken`, `brand-soft` and `exam-soft` in both themes.
- Overlays use `scrim` behind sheets and dialogs.

### Type

- Two Google Fonts families: **Bricolage Grotesque** (`display`) for titles, scores and level badges, and **Instrument Sans** (`text`) for everything people read or tap. Load both from Google Fonts (`components/bundle.css` imports them); on Android and iOS bundle the same families.
- Use `display-xl` once per screen at most (onboarding, results). Tab titles are `display-l`, screen and section titles `heading-1`, card titles `heading-2`, list headers `heading-3`.
- Reading passages, transcripts and long feedback are `body-l` at a 60–72 character measure. Default UI text is `body`; emphasis is `body-strong`; chips, tags and compact buttons are `label`; metadata is `caption`.
- Scores use `score-xl` for the headline result and `score-m` for per-skill values. Timers and scores always use tabular numerals (`font-variant-numeric: tabular-nums`, the `.ex-num` class).

### Space, shape, depth

- Everything sits on a 4px grid: `space-1` (4) to `space-16` (64). Screen side margins and card padding are `space-4`; gaps between cards and sections are `space-6`; answer options stack at `space-3`.
- Touch targets are at least `size-tap` (48px). Primary buttons are full width at the bottom of exercise screens.
- Corners: `radius-sm` for exam tags, `radius-md` for buttons, inputs and answer options, `radius-lg` for cards, `radius-xl` for bottom sheets, `radius-pill` for skill chips, level badges and the record button.
- Depth is quiet: resting cards get `shadow-sm` plus a `border` hairline; the floating record button gets `shadow-md`; sheets and dialogs get `shadow-lg` over `scrim`. No other shadows, no gradients, no glass.

### Layout and motion

- Mobile first, one column, 360–430px wide; tablets center the column at 560px. Navigation is a bottom tab bar: Home, Practice, Mock tests, Tutor, Progress; profile and settings open from the avatar in the header.
- Exam mode (a mock test under real timing) removes the tab bar and swaps the header for the `ExamHeader`; nothing else on screen may compete with the timer.
- Motion is short and functional: 150–250ms, ease-out, for state changes and sheet entry. The level-up moment may run longer (up to 600ms). Respect the system's reduce-motion setting: replace movement with a cross-fade.

### Imagery

- No stock photography. Illustrations, when needed, are flat shapes in the palette, built from the same rounded geometry as the mark.
- The chameleon appears as the logo, the app icon and in empty and celebration states. It is never a talking character in feedback: feedback speaks for itself.

## The logo

- Files live in the Logos asset group: the horizontal logo (mark plus wordmark), the mark alone, the wordmark alone and the app icon, each in full color, ink and white where it applies.
- Use `examelon-logo.svg` on `canvas` and `surface` in the light theme, `examelon-logo-dark.svg` on dark surfaces, `examelon-logo-white.svg` on `brand` or `exam` fills and on photography, and `examelon-logo-ink.svg` for one-color print.
- Keep clear space on every side of the logo equal to a quarter of the mark's height.
- Minimum sizes: the horizontal logo 96px wide, the mark 20px tall, the wordmark 64px wide.
- The wordmark is custom-drawn lettering, not a font. Never retype "examelon" in a font to stand in for it; in running text the name is written "Examelon" with a capital E.
- Don't stretch, rotate, outline, shadow or recolor the logo outside the supplied versions. One exception: in the level-up celebration the mark may take the color of the level just reached (`level-a1` … `level-c2`).

## Iconography

- Examelon's own icons are in the Icons asset group: one per skill (`skill-listening.svg` … `skill-vocabulary.svg`) plus `exam-timer.svg` and `level-up.svg`. They are drawn on a 24px grid with a 2px stroke and round caps and joins, matching the wordmark's rounded terminals, in `ink` (#14231C).
- To color an icon, use it as a CSS mask (`.ex-icon` with `--ex-icon: url(...)` takes `currentColor`), or in native code tint the vector. Skill icons take their skill color; icons on fills take the fill's `on-…` token.
- Icon sizes are `size-icon` (24) by default and `size-icon-sm` (16) inside chips and tags.
- For general interface icons (back, close, settings, share) use Lucide at 2px stroke, which matches this style. Lucide is not bundled in this system; add it from its package.
- No emoji as icons or decoration.

## Components

- The component previews here are plain HTML with the classes in `components/bundle.css` (prefix `ex-`). They are the reference for the web, marketing pages and the PDF report, and the spec for the Compose implementation in the app: map every token name to the Compose theme one-to-one.
- Components: `Button`, `SkillChip`, `ExamTag`, `LevelBadge`, `SkillLevelCard`, `AnswerOption`, `RecordButton`, `ExamHeader`. Each has a README with when to use it and what to provide.
