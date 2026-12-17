# Duolingo English Test

Code `det`. Status: **planned 2026-12-17; phase 1 (profile and score conversion) and phase 2 (engine work) done.** This file is the plan; it becomes the exam's notes as each phase lands, as in `cambridge-c1/`. The owner accepted the recommended decisions below on 2026-12-17 ("prossiga").

Official sources, read on 2026-12-17:
- *DET Question Guide (2026)*, version of 2026-11-20 (englishtest-static.duolingo.com, "Questions Guide 2026.pdf").
- *Scoring Guide for Teachers, 2026* (englishtest-static.duolingo.com, "DET_Scoring Guide for Teachers (2026).pdf"), section 2.

Prep sites (LingoLeap in `docs/02`) are not a source for this exam any more.

## The real exam, as the 2026 guides describe it

About an hour, taken at home, every question on its own timer. Most of the first part is **adaptive**: each answer makes the next question easier or harder. The guide lists the question types in this order:

| # | Question type | Time | Number | Subscore | Adaptive | Scoring |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | Read and Select: is this a real English word? | 5 s each | 15–18 | Reading | yes | right or wrong; no answer in 5 s is wrong |
| 2 | Fill in the Blanks: type the second half of one word in a sentence | 20 s each | 6–9 | Reading | yes | right or wrong, spelling must be exact |
| 3 | Read and Complete: type the missing endings of words in a paragraph | 3 min each | 3–6 | Reading | yes | each word on its own, spelling exact |
| 4 | Listen and Type: type the sentence you hear (up to 3 plays) | 1 min each | 6–9 | Listening | yes | partial credit, by closeness to the sentence |
| 5 | Interactive Reading: one passage, six questions one at a time | 7 or 8 min a passage | 2–3 passages | Reading | yes | right or wrong, except Highlight |
| 6 | Interactive Listening: one scenario, three tasks | 6 min 30 s + 75 s a scenario | 2–3 scenarios | Listening (+ Writing) | yes | see below |
| 7 | Write About the Photo | 1 min each | 3 | Writing | no | writing criteria |
| 8 | Interactive Writing: an answer, then a follow-up on a new angle | 30 s prep, 5 min + 3 min | 1 | Writing | no | writing criteria, both parts together |
| 9 | Speak About the Photo | 20 s prep, 90 s | 1 | Speaking | no | speaking criteria |
| 10 | Read, Then Speak: a written question, answered aloud | 20 s prep, 90 s | 1 | Speaking | no | speaking criteria |
| 11 | Interactive Speaking: a character asks 3–4 questions on each of two topics | 35 s each | 6–8 | Speaking | yes | speaking criteria |
| 12 | Writing Sample | 30 s prep, 5 min | 1 | Writing | no | writing criteria; sent to schools |
| 13 | Speaking Sample | 30 s prep, 3 min | 1 | Speaking | no | speaking criteria; video sent to schools |

**Interactive Reading**, per passage, in order: Complete the Sentences (3–10 missing words, chosen from options), Complete the Passage (the missing sentence between the two halves, chosen from options), Highlight the Answer twice (drag over the words in the text that answer a question; partial credit), Identify the Idea (main idea, from options), Title the Passage (from options). Every test has a story and a factual text; at least one passage gets 8 minutes.

**Interactive Listening**, per scenario, in order, sharing 6 min 30 s:
- Listen and Complete: 3–4 sentences about the scenario with a part missing. Type it, in the speaker's words or your own. Close answers earn credit, and small spelling mistakes do not count. The scenario can be replayed at will.
- Listen and Respond: a conversation of 5–6 turns. The other person speaks, and you choose your reply from options. Each clip plays **once**. After each choice the screen shows a tick or a cross, **and the right reply**, so the conversation can go on.
- Summarize the Conversation (75 s): a written summary. It is marked as writing and also feeds Listening.

Each test has at least one conversation between two students and one between a student and a professor.

**Writing and speaking criteria:** content, discourse coherence, grammar and lexis; speaking adds fluency and pronunciation.

**Changes from what `docs/02` said:**
- Interactive Listening now has three named tasks.
- The Writing and Speaking Samples are now scored: the 2026 guide gives each a subscore and criteria. They were described as ungraded before.
- No other type was added or dropped.

**Scoring** (Scoring Guide 2026, §2):
- **Scale:** 10 to 160 in steps of 5, overall and for each of four subscores: Listening, Speaking, Reading, Writing.
- **Overall:** the average of the four, rounded **up** to the next 5.
- **Combined subscores:** the average of their two parts. Comprehension (R+L), Conversation (S+L), Literacy (R+W), Production (S+W).
- **CEFR, from the official table (§2.4):**

| CEFR | DET | | CEFR | DET |
| --- | --- | --- | --- | --- |
| C2 | 155–160 | | B1 | 60–95 |
| C1 | 130–150 | | A1–A2 | 10–55 |
| B2 | 100–125 | | | |

Below B1 the table has one band, "A1–A2", with no line between A1 and A2. The same page compares DET with IELTS and TOEFL (for example DET 120 = IELTS 6.5 = TOEFL 87–92, on the 0–120 TOEFL scale).

## How Examelon will model it

### Decisions (the recommendations, accepted 2026-12-17)

1. **Sections.**
   - **The constraint:** `ExamProfile` has one section per skill (`problems()` refuses a repeated skill), and the result is computed per section. The real DET mixes skills in its order.
   - **Recommendation:** four timed sections, close to the real order: Reading (types 1, 2, 3, 5), Listening (4, 6), Writing (7, 8, 12), Speaking (9, 10, 11, 13).
   - **What moves:** Listen and Type goes after Interactive Reading instead of before it. Summarize the Conversation stays inside its listening scenario, because it needs the conversation fresh, but is marked as Writing (see the engine work).
   - **Rejected alternative:** allowing several sections per skill. It changes the shared engine and every result screen for one ordering detail.
2. **Adaptivity.**
   - **The gap:** the DET is adaptive question by question. Our engine has two-stage sections (TOEFL): stage 1 is the same for everyone and decides how hard stage 2 is.
   - **Recommendation:** make Reading and Listening two-stage. Stage 1 is Read and Select, Fill in the Blanks and half of Listen and Type. Stage 2 is the rest. The result says, as TOEFL's does, that the real exam adapts after every question.
   - **Later:** a continuous adaptive engine, which `docs/15` already lists as a gap.
3. **Timer per question.**
   - **The gap:** the DET's short clocks (5 s, 20 s, 1 min) are its main feature. Without them Read and Select is a different task. Today a mock section has one clock.
   - **Built (phase 2):** per-question and per-block time limits in the generic engine (`ExamTask.itemSeconds`, `ExamTask.partSeconds`). The app shows the countdown and moves on when it runs out; the server keeps enforcing the section's clock (plus 30 s). A per-question window on the server was left out: it would need a request per question, and the section clock already stops a learner from thinking longer overall. A modified app could give itself more time on one question, inside the section's time.
   - **Flow rule:** an unanswered item is marked wrong, as in the real exam. This is the one case where the test moves on without an answer; it is time running out, not a Next button, so the flow rules ("Next only after an answer") still hold.
   - **Reuse:** PTE needs the same engine.
4. **Highlight the Answer.**
   - **Recommendation:** a new engine, `HIGHLIGHT`. The learner selects a span of the passage. The key is the span, plus the spans that still count as close. The score is the overlap between the two, as the real exam gives partial credit.
   - **Cheaper alternative:** a multiple choice between four spans of the text. It is not the same skill, so not recommended.
5. **Listen and Respond.**
   - **Recommendation:** build it faithfully: a conversation of 5–6 turns, each clip played once, a choice of replies, then a tick or cross and the right reply before the next turn.
   - **Conflict to settle:** this shows a key during the test. That is how the DET works, and it stays inside one item.
6. **Does a DET test change the learner's level?**
   - **The case for:** the table covers A1 to C2.
   - **The case against:** it cannot tell A1 from A2.
   - **Recommendation:** `resultLevels = A1..C2`, so it counts, as TOEFL and IELTS do. Below 60 the result shows "A1–A2" and the DET score, never A1 or A2 alone.
   - **Alternative:** treat the bottom band as a gap and not count it, as with Cambridge (B2–C2) and TOEIC (A1–C1).
7. **The interviewer of Interactive Speaking.**
   - The real one is a Duolingo character. We use neither their characters nor their name on screen beyond the descriptive "Duolingo English Test" (`docs/15`, Legal).
   - **Recommendation:** a plain speaking prompt with our own voice reading the question.

### Score conversion

Built in `shared/.../exam/det/DuolingoEnglishTest.kt`, with tests (`DuolingoEnglishTestTest`).

- **Per skill:** each skill's estimate becomes a score inside the official CEFR band, by its position in the level, as Cambridge does. B1 runs from 60 to 95, B2 from 100 to 125, C1 from 130 to 150, C2 from 155 to 160, and A1–A2 from 10 to 55. Scores fall on steps of 5, with a range of ± 10, which is ours: Duolingo publishes none.
- **Overall:** the average of the four, rounded up to 5. Then the four combined subscores, rounded up the same way: the guide only shows exact averages for them **(verify)**.
- **Tests:** every band edge, and the rounding with the guide's own example (90, 100, 110, 120 gives 105).

### Where each question will come from

Everything specific to the DET lives in `exams/det/content/` and is tagged `det`. Shared content in `content/` is used only where it is already tagged `det`.

| Type | Engine | Source |
| --- | --- | --- |
| Read and Select | `MULTIPLE_CHOICE`, options Yes and No | **New:** real words by CEFR level plus pseudo-words, ours (see Content) |
| Fill in the Blanks | `FILL_BLANKS`, one gap, first half shown | **New:** sentences with one cut word |
| Read and Complete | `FILL_BLANKS`, C-test paragraph | **New:** DET-format paragraphs (title, first and last sentence whole, gaps never next to each other). TOEFL's Complete the Words texts stay TOEFL's. |
| Listen and Type | `DICTATION` | Shared dictation sets (`content/exercises`, topic `dictation`): 145 are already tagged `det`. Plays: 3. |
| Interactive Reading | `FILL_BLANKS` with options, `MULTIPLE_CHOICE`, **new** `HIGHLIGHT` | **New:** passages of about 250–350 words (verify against the guide's samples), one story and one factual per test |
| Interactive Listening | one recording per scenario: `FILL_BLANKS` gaps on the description, `MULTIPLE_CHOICE` turns marked as they go, a `WRITTEN_RESPONSE` summary | **New:** scenarios with recordings, student–student and student–professor (`exams/det/content/listening/`) |
| Write About the Photo, Speak About the Photo | `WRITTEN_RESPONSE` on a picture recording; a speaking question with the picture | **New:** CC0 photos of scenes and objects, with sources in `exams/det/content/photographs/SOURCES.md`. TOEIC's pictures stay TOEIC's. |
| Interactive Writing | two `WRITTEN_RESPONSE` items in one block (5 + 3 minutes) | **New:** prompt pairs (the second asks for a new angle) |
| Read, Then Speak; Writing and Speaking Sample | speaking, `WRITTEN_RESPONSE` | Shared speaking topics (`topics-01` to `-04`, tagged `det`) and writing prompts tagged `det` (`short_opinion`, `personal_response`) |
| Interactive Speaking | speaking | Shared interview prompts (`interview-01`, `-02`), tagged `det` as well (they are not yet), grouped into two topics of 3–4 questions |

**One mock test, at the middle of each official range:**

| Section | Items |
| --- | --- |
| Reading | Read and Select 16, Fill in the Blanks 8, Read and Complete 4 paragraphs, Interactive Reading 2 passages |
| Listening | Listen and Type 7, Interactive Listening 2 scenarios |
| Writing | 3 photos, Interactive Writing (question and follow-up), Writing Sample 1 |
| Speaking | Photo 1, Read Then Speak 1, Interactive Speaking 7, Speaking Sample 1 |

That is about 60 minutes, as in the real exam.

## Engine work (phase 2, built 2026-12-17)

All of it is generic: no DET-only code outside `exam/det/` and `mock/det/`. The task rules are listed in `docs/15-mock-tests-plan.md` ("Task rules").

1. **Timers per question and per block** (`itemSeconds`, `partSeconds`): the app counts down and moves on; an unanswered question is sent unanswered and scores nothing. `MockViewModelTest` covers the edges.
2. **`HIGHLIGHT`**: a new `ExerciseEngine` value; `HighlightScoring` compares the selected words with each accepted span (F1 overlap: 0.9 or more is full marks, 0.5 half, less nothing), with tests. The app shows the passage as words: a tap selects a word, another tap stretches the selection, a tap inside clears it. The content gate checks that every accepted span is words of the passage, in order. Sets with Highlight questions must use a mock-only topic (`det_interactive_reading`), which Practice neither lists nor opens, so older apps never receive the new type.
3. **Listen and Respond**: a block whose task has `feedback` marks each choice as it is made (`POST /v1/mock/{id}/sections/{n}/check`), fixes it, and shows the right reply before the next turn. With `segments`, each question plays only its own stretch of the scenario's recording (its evidence span): the players gained `playRange` on Android, iOS and the web. A turn plays once; the scenario's description plays as often as wanted (`audioPlays = 99`).
4. **Lenient typed answers**: *not built as edit distance.* Listen and Complete gaps list their accepted answers (spelling variants included) and are marked by the usual typed-answer rules (case and punctuation ignored). Meaning-based marking stays a known gap.
5. **Summarize the Conversation counts as Writing**: `writtenSkill = "writing"` on the task, honoured when the section is scored. The summary is a new `ListeningEngine.WRITTEN_RESPONSE` question of the scenario (migration V36), assessed by `WritingScoring`; it is shown without the recording. Recordings with a written answer cannot go into a listening practice test (bundle gate).
6. **Pictures**: Write About the Photo uses picture recordings (`det_photo`, played 0 times) with a written question; Speak About the Photo uses the same pictures in a speaking question (`photo = true`). Speaking tasks now name their prompts (`speakingTask`), a preparation time (the app starts recording when it ends) and the exam's answer length, capped at two minutes, the most one recording holds on the server.
7. **Result screen**: the combined subscores and the "A1–A2" label come from the DET report (phase 4); the result screen already lists whatever sections a report gives.

## Content to create (draft, then review by a person)

Built 2026-12-17 as drafts (see "Phase 3" below for what a person still reviews).

| What | First pool, as built | Where |
| --- | --- | --- |
| Read and Select | 8 sets × 12 words (A2–C1): 48 real words and 48 **pseudo-words**, each checked against a public-domain word list | `content/exercises/vocabulary-det-read-and-select.json` |
| Fill in the Blanks | 8 sets × 6 words; the key accepts the missing letters or the whole word | `content/exercises/vocabulary-det-fill-in-the-blanks.json` |
| Read and Complete | 12 paragraphs × 10 gaps (C-test), 3 per level | `content/exercises/reading-det-read-and-complete.json` |
| Interactive Reading | 8 passages × 6 questions (4 stories, 4 factual), 2 Highlight questions each, with more than one accepted span where a shorter answer is also right | `content/exercises/reading-det-interactive-reading.json` (mock tests only: Practice does not list topic `det_interactive_reading`) |
| Interactive Listening | 6 scenarios (A2–C1; 3 student–student, 3 student–professor), 9 questions each | `content/listening/listening.json` (`det_scenario`) |
| Photos | 10 CC0 photos (scenes and objects, no recognisable faces, no readable brands or addresses), one written question each; the same pictures serve Speak About the Photo | `content/photographs/` (`det_photo`), sources in `images/SOURCES.md` |
| Interactive Writing | 10 question and follow-up pairs, with a model answer and content points | `content/exercises/writing-det-interactive-writing.json` |
| Speaking and writing prompts | the shared ones tagged `det`; the 152 interview prompts are now tagged `det` too | `content/speaking/` |

A learner sees repeats from about the fourth test with these pools. They grow after the first version, as IELTS and Cambridge do.

## Phases

1. **Profile and score conversion** in `shared/`, with tests. **Done 2026-12-17.** Section times are the sum of the real per-question timers, a ceiling until per-question timers exist.
2. **Engine work.** **Done 2026-12-17** (see "Engine work").
3. **Content**, as drafts with the quality gates. **Done 2026-12-17** (see "Content to create").
4. **Mock definition** `server/domain/.../mock/det/DetMock.kt`, listed in `MOCK_EXAMS` (server) and in `composeApp/.../AppNavigation.kt`. A test (`DetMockTest`) builds a whole test from the files. **Done 2026-12-17.**
5. **Real run**:
   - in the local QA harness (`tools/qa/start.sh exams/det`), a whole test in the browser;
   - the flow rules, and the timeouts per question;
   - the result, Progress and the review;
   - on a phone: the microphone and the three plays of Listen and Type.

   **Done in the browser 2026-12-17** (web, local harness): per-question and per-block timers and the move on when they run out, Next only after an answer, Highlight, the scenario's lines and marked turns, the summary, photos in writing and speaking, preparation time with recording starting by itself, the result with the combined subscores, and the review. Fixed on the way: stage 2 opened with stage 1's answers, the introductions said every recording plays 3 times, shared practice sets showed practice instructions, and a right turn was shown as an error. Not covered locally: Listen and Type's audio (its clips are in the production catalog only) and a phone.
6. **Review and load**: a person reviews every key and every pseudo-word, then the content is loaded in production.

## Known gaps against the real exam (expected in the first version)

- Two-stage adaptivity instead of adaptivity after every question.
- Listen and Complete is marked against accepted answers, not by meaning.
- Interactive Speaking does not adapt its questions to the answers.
- Writing and speaking are marked by our software. Duolingo uses its own AI and human review.
- Listen and Type moves after Interactive Reading, to keep one section per skill.
- The Samples are not sent anywhere; they are only marked.
- Generated voices, and our photos rather than the exam's.
- The per-question timers are counted by the app; the server enforces only each section's clock.
- The Speaking Sample is capped at 2 minutes (the real one allows 3), the most one recording holds on the server.
- Interactive Writing's 30 seconds to read and Interactive Listening's 75 seconds for the summary are inside their block's time, not separate clocks.

## What the owner does after the merge of each phase

- **Phase 3:** review the keys and the pseudo-words in the dashboard, then publish them.
- **Phase 3 audio:** listen to the scenarios before publishing.
- **Phase 4:** load the content in production (`docs/engineering/operations.md`). The DET card then opens the test.
