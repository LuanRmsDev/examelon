# Cambridge C1 Advanced

Code `cambridge_c1_advanced`. Status: **planned 2026-12-16; slice 1 built (profile and score conversion in `shared/`).** The mock definition, the new item types and the content do not exist yet. Official sources: Cambridge's C1 Advanced format page and "Understanding the Statement of Results, C1 Advanced" (2026); `docs/02-exams-reference.md` lists them.

## The real exam, as modelled

| Paper | Time | Questions | Parts | Audio |
| --- | --- | --- | --- | --- |
| Reading and Use of English | 90 min | 56 | 1 Multiple-choice cloze (8), 2 Open cloze (8), 3 Word formation (8), 4 Key word transformation (6), 5 Multiple-choice text (6), 6 Cross-text multiple matching (4), 7 Gapped text (6), 8 Multiple matching (10) | none |
| Writing | 90 min | 2 tasks | 1 Essay (compulsory), 2 one task chosen from three: article, email or letter, report, review. 220 to 260 words each | none |
| Listening | about 40 min | 30 | 1 Three short extracts (6), 2 Monologue, sentence completion (8), 3 Interview, multiple choice (6), 4 Five monologues, multiple matching (10) | plays **twice** |
| Speaking | 15 min per pair | 4 parts | Interview, long turn on pictures, collaborative task, discussion; two examiners and a partner | none |

Part 4 of the first paper is marked 0 to 2 per question; the others are one mark. **(verify)** The part sizes above were not re-read on Cambridge's format page in this session; check them before the content is written.

**Scoring.** Each of the four skills and Use of English gets a score on the Cambridge English Scale. The overall score is **the average of the five** (Cambridge, Statement of Results factsheet). Overall grades: A 200 to 210 (C2), B 193 to 199 (C1), C 180 to 192 (C1), Level B2 160 to 179. Scores of 142 to 159 get no grade, level or certificate, and lower ones are not reported.

**Our version of it** (decided 2026-12-16):

- The result keeps Cambridge's own scale. A learner who does badly sees **"Below B2"** (under 160), never A1, A2 or B1, because Cambridge's table does not support them.
- Reading and Use of English are one paper. The mock measures one Reading estimate; Use of English takes it too, unless the test measures it apart, so Reading counts twice in the overall, as the two components do in the real average.
- The estimate is put on the scale by CEFR level: C2 starts at 200, C1 at 180, B2 at 160, and the position inside the level moves the score up to the next level's start. The range shown (plus or minus 4 per component, 3 overall) is ours; Cambridge publishes none. Code: `shared/.../exam/cambridge/CambridgeC1Advanced.kt` and its test.
- **The general level does not use any of this.** It uses the rule every exam shares: per skill, the average of the newest placement test and the newest test of each exam, then the four core skills (`docs/05`). The Cambridge scale is only how this exam's result is shown. The paper "Reading and Use of English" feeds the Reading skill.
- The items are drawn from B1, B2 and C1. B1 is there on purpose: the level estimator needs items below a learner's level to place them there, and without it every weak learner would be estimated as the lower half of B2.

## Where each part's questions come from

Not decided yet; it is slice 3 and 4 of the plan below. Everything is to be written for this exam and tagged `cambridge_c1_advanced`; nothing is shared with another exam.

## Plan

1. **Profile and score conversion** (built): `shared/.../exam/cambridge/`, with tests.
2. **Engine gaps.** Recordings that play twice (the profile says 2; check the audio player and the server rule support it). Item types for key word transformation and word formation, with one quality gate shared by import and editor, and an admin screen for them (`docs/engineering/new-feature-checklist.md`, section 2). Open cloze probably fits the existing fill-blanks engine; gapped text and multiple matching probably fit ordering and matching.
3. **Mock definition** in `server/domain/.../mock/cambridge/`, registered in `MOCK_EXAMS` in `Application.kt` and in `AppNavigation.kt`.
4. **Content**, as drafts for the owner's review: about three per part to start (as IELTS did), growing after.
5. **Checklist**: OpenAPI and `security-review.md` rows if there is a new route or table, the flow rules in a real browser (Next only after an answer, the menu says "Exams"), and what the owner must do after the merge.

## Known gaps against the real exam (planned)

- Speaking will be eight interview-style questions marked by software; the real test is paired, with pictures and two examiners. A long turn on pictures needs images in exercises, and the collaborative task needs an AI partner.
- Writing is marked by the rules-based scorer, not an examiner.
- As in every Examelon mock test, the learner cannot go back inside a section.
