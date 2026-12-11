# 09 — Roadmap

**Do not try to build everything at once.** The phases follow the original plan, with two adjustments:

- Choosing a target exam and getting recommendations is part of the MVP, because it is the core concept of the product.
- TOEIC and SVAR are added to the exam simulations.

```mermaid
flowchart LR
  P1[Phase 1 · MVP<br/>Skill practice + AI feedback<br/>+ exam-aware recommendations] --> G1{Gate 1}
  G1 --> P2[Phase 2 · Advanced learning<br/>AI tutor, pronunciation,<br/>mock tests, study plan]
  P2 --> G2{Gate 2}
  G2 --> P3[Phase 3 · Exam preparation<br/>Exam-specific simulations,<br/>rubrics and score estimates]
  P3 --> P4[Phase 4 · Growth<br/>Premium, limits, gamification,<br/>notifications]
```

## Phase 1 — MVP (top priority, first public version)

- [ ] Sign-up and user profile, including optional target exams (ONB-01…09)
- [ ] Initial level diagnostic (ONB-06)
- [ ] Skill-first home, free browsing with filters, exam tags on exercises (NAV-01…06)
- [ ] Recommendations based on the target exam and weak points (NAV-02, PRG-05)
- [ ] Listening with objective questions (LIS-01…07)
- [x] Reading with objective questions (RDG-01…05): 1,010 questions on 183 passages, same engine (`docs/13-exercises-plan.md`)
- [x] Grammar & Vocabulary (GRV-01…03): exercise engine, 25 topics, 1,000+ questions (`docs/13-exercises-plan.md`)
- [x] Listening & writing and Reading & writing (combined skills): 4,450 dictation-family items and 1,027 read-then-write tasks (`docs/13-exercises-plan.md`)
- [~] Writing (WRT-01…06): 1,014 prompts for every exam task type, editor with word count, rule-based feedback and model answers (`docs/13-exercises-plan.md`); AI correction still to do
- [ ] Speaking with recording, transcription and basic feedback (SPK-01, 02, 04–06, 08–11, 15)
- [ ] Basic feedback per skill
- [ ] Progress dashboard and exercise history (PRG-01…04)
- [ ] Evolution by test type, current English level and level history (PRG-11…13)
- [ ] Share progress as PDF (PRG-10)
- [ ] Basic CMS with review workflow (CMS-01…06)
- [ ] Account deletion and data export (ACC-01)

**Content focus:** start with the task types shared by the most exams (see the shared task map in 02).

**Gate 1 (to move on):** the estimated level matches human raters and the first users' official results closely enough, and users come back every week.

## Phase 2 — Advanced learning

- [ ] AI tutor with conversation and role-plays (TUT-01…10)
- [ ] Advanced pronunciation analysis (SPK-07)
- [ ] AI examiner by voice (SPK-13)
- [ ] Personalized exercises from the user's own mistakes (GRV-04, TUT-07)
- [ ] Mock tests by section and generic full mock tests (SIM-01, 02, 05, 09, 11)
- [ ] Calibrated CEFR assessment (PRG-07)
- [ ] Personalized study plan (PLN-01…03)
- [ ] Flashcards and spaced repetition (GRV-05, 06)

**Gate 2:** AI cost per active user is understood and sustainable; the scoring calibration is good enough to show exam-scale estimates.

## Phase 3 — Exam preparation

- [ ] IELTS simulation (Academic and General Training)
- [ ] TOEFL iBT simulation (2026 format, multistage adaptive)
- [ ] Cambridge simulation (B2 First, C1 Advanced, C2 Proficiency)
- [ ] Duolingo English Test simulation (item-level adaptive)
- [ ] PTE Academic simulation
- [ ] TOEIC Listening & Reading simulation
- [ ] SVAR simulation
- [ ] Exam rubrics and exam-scale score estimates (SPK-12, WRT-08, SIM-08)
- [ ] Advanced reports, mock test history and comparison (SIM-10, PRG-08, 09)
- [ ] AI partner candidate for paired speaking (SPK-14)

## Phase 4 — Growth

- [ ] Premium subscriptions (ACC-02, 04)
- [ ] AI usage limits per plan (ACC-03)
- [ ] Premium content (ACC-05)
- [ ] Leaderboards and gamification (ENG-01, 03)
- [ ] Daily challenges (ENG-02)
- [ ] Notifications and reminders (PLN-04)
- [ ] Later: a plan for schools and teachers (ACC-06)

> **Open decision:** with this order, the MVP launches as a free beta and charges only from Phase 4. If revenue is needed earlier, move ACC-02…04 into Phase 1 or 2.
