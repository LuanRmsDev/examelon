# 04 — User experience

## Navigation

Bottom tab bar on mobile, side navigation on web:

| Tab | Content | Phase |
| --- | --- | --- |
| **Home** | Recommendations, the skill grid, "continue where you left off", target exam and countdown | P1 |
| **Practice** | Browse all exercises by skill and task type, with filters | P1 |
| **Mock tests** | Sectional and full mock tests | P2 |
| **Tutor** | AI tutor conversations and role-plays | P2 |
| **Progress** | Current English level, evolution by skill and by test type, history, estimates, "Share as PDF" | P1 |

Profile and settings are reached from an avatar in the header.

```mermaid
flowchart LR
  D[Diagnostic<br/>level per skill] --> R[Recommended<br/>by target exam]
  D --> F[Free choice<br/>any skill]
  R --> T[Exercise<br/>by skill]
  F --> T
  T --> S[Result & feedback<br/>estimated score]
  S -->|updates recommendations| R
```

The target exam only changes recommendations. Every exercise is always open.

## Screens

| Screen | Purpose | Key elements |
| --- | --- | --- |
| Welcome / Sign in | Get the user in quickly | Email, Google, Apple; short value proposition |
| Onboarding | Personalize the app | Goal → target exam (optional, several allowed) → exam date and target score (optional) → current level → native language → microphone check → offer of the diagnostic |
| Diagnostic | Measure the starting level | Adaptive mixed-skill test (about 15–20 min), progress bar, can be paused |
| Home | Daily starting point | Target exam chip (tap to change), countdown, "Recommended for you" (3–5 cards), skill grid, "Continue", recent activity |
| Skill hub (one per skill) | Browse one skill | Task types with exam tags, CEFR filter, duration, practice/exam mode toggle |
| Exercise player | Do an exercise | Header with timer, progress and mode badge; task area rendered by the item's engine type; submit; exit with confirmation |
| Result (objective items) | Learn from answers | Score, right and wrong answers, explanations, transcript with the answer highlighted, "Try a similar one", "Ask the tutor" |
| Speaking feedback | Understand a spoken answer | Play back the recording, transcript with highlighted issues, scores per criterion, word-level pronunciation, improved model answer, "Record again" |
| Writing feedback | Understand a written answer | Inline corrections, scores per criterion, original and revised versions side by side, model answer, "Rewrite" |
| Mock test lobby → sections → report | Rehearse an exam | Exam profile, rules, instructions screen per section, real timing, breaks where the exam has them, consolidated report |
| Progress dashboard | See improvement | **Current level card** (overall CEFR level plus one level each for Listening, Speaking, Reading, Writing, Grammar and Vocabulary; each with its status — Not assessed, Provisional, Established, Needs update — progress to the next level, and "N more exercises to confirm" while provisional); skill trend lines; **"By test type" list** with a sparkline and trend arrow per task type; accuracy and time; recurring difficulties; estimated exam score range; **"Share as PDF"** button |
| Test type detail | Understand one task type | Trend chart, attempts, average and best score, average time, last practiced, recurring mistakes, exams where it appears (with each exam's own name for it), "Practice this now" |
| Level history | See how the level changed | Timeline of overall and per-skill level changes |
| Share as PDF | Create and share a progress report | Choose the period (last 30 days, 90 days, all time, custom) and the sections; choose whether to show name and target exam; preview; generate; share sheet or save |
| AI Tutor | Practice conversation | Scenario picker, text or voice chat, corrections shown inline, session summary with key mistakes and new words |
| Profile & settings | Control the account | Target exams, goals, native language, notifications, privacy (recordings, delete data), subscription, sign out |
| Paywall | Upgrade (P4) | Plan comparison, AI usage limits, restore purchases |

## Key user flows

**F1 — First run**
1. Sign up and set the goal.
2. Optionally pick a target exam and date, state the current level and native language, and check the microphone.
3. Take the diagnostic now or later.
4. Land on Home with recommendations.

**F2 — Recommended practice**
1. Home → a "Recommended for you" card.
2. Exercise player → submit.
3. Result with feedback.
4. Recommendations update.

**F3 — Free practice**
1. Practice tab, or a skill on the grid.
2. Filter by task type, exam, level or duration.
3. Pick any exercise and do it.

**F4 — Speaking task**
1. Read the prompt; the preparation timer runs.
2. Record; the response timer runs.
3. Wait for analysis, with a progress indicator (target under 10 s).
4. Speaking feedback screen; optionally record again.

**F5 — Writing task**
1. Read the prompt; check the word limits and timer.
2. Write and submit.
3. Wait for AI correction (target under 15 s).
4. Writing feedback screen; optionally rewrite.

**F6 — Mock test (P2/P3)**
1. Mock tests tab → choose an exam and a full or sectional test.
2. Read the rules, then the instructions screen for each section.
3. Take the sections under real timing and rules.
4. Consolidated report; saved to history.

**F7 — Tutor session (P2)**
1. Tutor tab → choose a scenario.
2. Converse by voice or text.
3. Session summary; optionally save exercises built from the mistakes.

**F8 — Change target exam**
1. Tap the exam chip on Home, or open Settings.
2. Add, switch or remove the exam.
3. Recommendations and score estimates update right away.

**F9 — Privacy control**
Settings → Privacy → view and delete recordings, or delete the account. The action is confirmed and takes effect within the stated time.

**F10 — Share progress as PDF**
1. Progress tab → "Share as PDF".
2. Choose the period and sections, and whether to include name and target exam.
3. Preview, then generate (target under 10 s).
4. The device share sheet opens (email, messaging apps, LinkedIn, files), or the user saves the file.

**F11 — Follow one test type**
1. Progress tab → "By test type" → pick a task type.
2. See its trend, scores, time and recurring mistakes.
3. Tap "Practice this now".

## Progress PDF report

A shareable summary of the user's progress (PRG-10). It is generated in English, with Examelon branding.

**Sections** (the user can turn each one on or off):

1. **Cover:** user's name (optional), report date, period covered.
2. **Current English level:** overall CEFR level and the level of each skill (Listening, Speaking, Reading, Writing, Grammar, Vocabulary), with status and confidence.
3. **Level history:** a timeline of level changes in the period.
4. **Evolution by skill:** one trend chart per skill.
5. **Evolution by test type:** a table with each practiced task type: attempts, average score, best score, trend (with a sparkline), last practiced.
6. **Target exam (optional):** exam name, date, estimated score range. Shown only when calibrated estimates exist.
7. **Mock tests (Phase 3):** history and comparison.
8. **Strengths, weak points and recommended next steps.**

**Rules:**

- Every page has a footer: "Estimated results from Examelon practice. Not an official score or certificate."
- No recordings, answers or email address are included.
- The layout must not look like an official certificate (no seals, no signatures, no exam-owner logos).
- No verification QR code or link (decided 2026-11-15). The PDF is a personal progress summary, not a credential.
- File name: `examelon-progress-YYYY-MM-DD.pdf`.
- The PDF is accessible (tagged), and charts have text alternatives.

## UX rules

1. **Practice mode and exam mode must look different** (badge and color) so users always know which rules apply.
2. **In exam mode, answers are never shown before the section ends.**
3. **Exam tags use a consistent format:** "Appears in: TOEFL · PTE · SVAR".
4. **Estimated scores are always ranges with a label,** for example "Estimated IELTS band: 6.5–7.0". Tapping one explains how it was estimated.
5. **Feedback leads with the top three issues,** not with every single error.
6. **AI processing states** show progress and never block the whole app.
7. **Interrupted sessions** (calls, app closed, connection lost) can be resumed.
8. **Offline:** downloaded exercises work without a connection, and the UI shows clearly which features need the internet.
9. **Accessibility:** screen-reader labels, transcripts for all audio, adjustable font size, dark mode, no information carried by color alone.
10. **Copy:** short sentences, plain English, an encouraging but honest tone. Address the user as "you".
