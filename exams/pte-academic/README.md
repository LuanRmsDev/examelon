# PTE Academic

Code `pte_academic`. Status: **planned 2026-12-17; phases 1 to 4 done (profile, engine, content, mock definition); phase 5 (QA) in progress.** This file is the plan; it becomes the exam's notes as each phase lands, as in `det/`. The owner accepted the recommended decisions below on 2026-12-17 ("you can go ahead").

Official sources, read on 2026-12-17:
- *PTE Academic Score Guide, Test Taker*, July 2025 (pearsonpte.com, "Score_Guide (Test Taker) - PTE Academic - July 2025"): item counts, scoring and traits per question type (section 7), the CEFR alignment (page 11) and the IELTS concordance (page 12).
- Pearson's test format pages: *Speaking & Writing*, *Reading*, *Listening* (pearsonpte.com/pte-academic/test-format/...): what each question shows, prompt lengths and times.
- *PTE changes 2025* (pearsonpte.com): two new speaking question types from 7 August 2025; the other 20 unchanged.

Prep sites (PrepEx in `docs/02`) are not a source for this exam any more.

## The real exam, as the 2025 guide describes it

About two hours (the guide's glossary says at most 2 h 15 min), at a test centre, **65–75 questions of 22 types** in three timed parts. Most speaking questions start recording by themselves after a short tone; every listening recording plays **once**, by itself.

**Part 1, Speaking and Writing (76–84 min)**

| # | Question type | Prompt | Time | Number | Skills scored | Scoring |
| --- | --- | --- | --- | --- | --- | --- |
| 0 | Personal Introduction | a request on screen | 25 s prep, 30 s | 1 | none (sent to schools) | not scored |
| 1 | Read Aloud | text up to 60 words | 30–40 s prep, then by length | 6–7 | Speaking (affects Reading) | content (word errors), pronunciation 0–5, oral fluency 0–5 |
| 2 | Repeat Sentence | a sentence of 3–9 s, plays once | 15 s | 10–12 | Listening and Speaking | content 0–3 (share of words in order), pronunciation, fluency |
| 3 | Describe Image | a graph, chart, map, table, process or picture | 25 s prep, 40 s | 5–6 | Speaking | content 0–6, pronunciation, fluency |
| 4 | Retell Lecture | a lecture up to 90 s (a picture may show for 3 s) | 10 s prep, 40 s | 2–3 | Listening and Speaking | content 0–6, pronunciation, fluency |
| 5 | Answer Short Question | a spoken question of 3–9 s (a picture may show) | 10 s | 5–6 | Listening | right or wrong (one or a few words) |
| 6 | Summarize Group Discussion (2025) | a discussion between 3 people, up to 3 min | 10 s prep, 2 min | 2–3 | Listening and Speaking | content (paraphrase, who said what, how the views relate), pronunciation, fluency |
| 7 | Respond to a Situation (2025) | an everyday situation up to 60 words, read and heard once | 10 s prep, 40 s | 2–3 | Speaking | content 0–6 (goal, context, register), pronunciation, fluency |
| 8 | Summarize Written Text | a text up to 300 words | 10 min | 2 | Reading and Writing | content 0–4, form 0–1 (one sentence, 5–75 words), grammar 0–2, vocabulary 0–2 |
| 9 | Write Essay | a prompt of 2–3 sentences | 20 min | 1 | Writing | content, development and coherence, form (200–300 words; 0 below 120 or above 380), linguistic range, grammar, vocabulary, spelling |

**Part 2, Reading (23–30 min)**, one clock for the part

| # | Question type | Prompt | Number | Scoring |
| --- | --- | --- | --- | --- |
| 10 | Reading and Writing: Fill in the Blanks (dropdown) | text up to 200 words, a list of options at each gap | 5–6 | 1 per right gap |
| 11 | Multiple Choice, Multiple Answers | text up to 350 words | 2–3 | +1 per right option, −1 per wrong one, never below 0 |
| 12 | Reorder Paragraphs | 4–5 boxes of text, up to 110 words in all | 2–3 | 1 per right pair of neighbours |
| 13 | Fill in the Blanks (drag and drop) | text up to 80 words, more words than gaps | 4–5 | 1 per right gap |
| 14 | Multiple Choice, Single Answer | text up to 110 words | 2–3 | right or wrong |

**Part 3, Listening (31–39 min)**, each recording once

| # | Question type | Recording | Number | Skills | Scoring |
| --- | --- | --- | --- | --- | --- |
| 15 | Summarize Spoken Text | 60–90 s; 10 min to write 50–70 words | 1 | Listening and Writing | content 0–4, form 0–2 (0 below 40 or above 100 words), grammar, vocabulary, spelling |
| 16 | Multiple Choice, Multiple Answers | 80–120 s | 2–3 | Listening | +1 / −1, never below 0 |
| 17 | Fill in the Blanks (type in) | 30–60 s, transcript with gaps | 2–3 | Listening and Writing | 1 per right word spelled right |
| 18 | Highlight Correct Summary | 30–90 s, choose the right summary | 2–3 | Listening and Reading | right or wrong |
| 19 | Multiple Choice, Single Answer | 30–60 s | 2–3 | Listening | right or wrong |
| 20 | Select Missing Word | 20–70 s, the end is a beep | 1–2 | Listening | right or wrong |
| 21 | Highlight Incorrect Words | 15–50 s, transcript with some wrong words | 2–3 | Listening and Reading | +1 per right word, −1 per wrong one, never below 0 |
| 22 | Write from Dictation | one sentence of 3–5 s | 3–4 | Listening and Writing | 1 per right word spelled right |

**Scores.** An overall score and four communicative skills (Listening, Reading, Speaking, Writing), each 10 to 90. The overall score is **not** the average of the four (guide, page 6). An integrated question counts in both skills it tests.

**CEFR alignment** (guide, page 11, unchanged from the previous guide; read against the chart's scale): A2 from 30, B1 from 43, B2 from 59, C1 from 76, C2 from 85. Dashed lines mark where a learner already manages the easiest tasks of the next level (24, 36, 51, 67, 80). Below 30 is below A2.

## How Examelon will model it

### Decisions (the recommendations, accepted 2026-12-17)

1. **Sections.**
   - **The constraint:** `ExamProfile` has one section per skill.
   - **Recommendation:** four timed sections in the real order: **Speaking** (types 1–7), **Writing** (8–9), **Reading** (10–14), **Listening** (15–22). Part 1 is speaking first and writing last, so splitting it in two keeps the order exactly.
   - **Clocks:** Speaking and Writing take the time of their questions (each has its own timer in the real exam). Reading has one clock for the section, as the real part. Listening has one clock, and Summarize Spoken Text has its own 10 minutes inside it.
   - Personal Introduction is left out: it is not scored.
2. **Integrated scoring.**
   - **The gap:** PTE's defining feature. Repeat Sentence counts for Listening and Speaking, Summarize Written Text for Reading and Writing, Write from Dictation for Listening and Writing, and so on. Today a task counts in its section's skill, or in one other (`writtenSkill`).
   - **Recommendation:** a generic `ExamTask.alsoCounts` (a second skill): the task's score counts in its section's skill and in that one. Each exam can use it; nothing changes for exams that do not.
   - **Alternative:** each task counts in its section only, and the result notes it. Cheaper, but Reading and Writing would be measured on far fewer questions than the real test uses.
3. **Questions that play a recording before a spoken answer** (Retell Lecture, Summarize Group Discussion, Answer Short Question, Respond to a Situation).
   - **The gap:** a mock speaking question plays audio only from the shared Listen & Repeat clips.
   - **Recommendation:** a speaking question can take its recording from a listening recording (`TaskSource` with a topic): it plays once, by itself, then the preparation time runs and recording starts by itself, as in the real exam. Its content is marked against the key points written with the recording (the scorer Retell already uses).
4. **Recording starts by itself.** PTE opens the microphone after a tone. Our mock already starts recording after the preparation time; Repeat Sentence and Answer Short Question need it to start when the recording ends (no preparation). Recommendation: `prepSeconds = 0` with a recording means "start when it ends".
5. **New question engines.**
   - **Highlight Incorrect Words:** the learner taps the words of the transcript that differ from what they hear. Scored +1 per right word, −1 per wrong one, never below 0. A new engine; like Highlight, it lives in a mock-only topic first, so older apps never receive it.
   - **Reorder Paragraphs:** the existing `ORDERING` engine, scored per right pair of neighbours (a scoring option on the item), not all or nothing.
   - **Fill in the Blanks (dropdown):** one multiple-choice question per gap, under the shared passage (1 point per gap, as the real exam).
   - **Fill in the Blanks (drag and drop):** the existing `MATCHING` engine: each gap chooses from one shared list of words, which has more words than gaps.
   - **Multiple answers:** the existing scoring already gives +1 / −1, never below 0.
6. **Does a PTE test change the learner's level?**
   - **The case for:** the scale covers A2 to C2, and below 30 is below A2.
   - **Recommendation:** count it, as TOEFL, IELTS and DET do: `resultLevels = A1..C2`. Below 30 the result says "below A2", never A1 on its own.
7. **Overall score.** Pearson does not publish how the overall is made, only that it is not the average. Recommendation: the average of the four, rounded, and the result says so ("Examelon's estimate; Pearson does not use a plain average").

### Score conversion

Built in `shared/.../exam/pte/PteAcademic.kt`, with tests (`PteAcademicTest`). The two task fields PTE needs, `ExamTask.alsoCounts` and `ExamTask.listenFirst`, are declared and checked by `ExamProfile.problems()`; phase 2 makes the engine honour them.

- **Per skill:** each skill's estimate becomes a score inside the official CEFR band, by its position in the level, as DET and Cambridge do: below A2 10–29, A2 30–42, B1 43–58, B2 59–75, C1 76–84, C2 85–90. Whole points, with a range of ± 3 (ours: Pearson publishes none).
- **Overall:** the average of the four, rounded (decision 7).
- **Tests:** every band edge, the ends of the scale (10 and 90), and the rounding.

### Where each question will come from

Everything specific to PTE lives in `exams/pte-academic/content/` and uses topics with the `pte_` prefix. Shared content in `content/` is used only where it is already tagged `pte_academic`.

| Type | Engine | Source |
| --- | --- | --- |
| Read Aloud | speaking, read aloud | Shared: `content/speaking/read-aloud-*` (481 prompts tagged `pte_academic`, all 40 words or fewer, inside PTE's 60) |
| Repeat Sentence | speaking, repeat | Shared Listen & Repeat clips (as TOEFL) |
| Describe Image | speaking with a picture | **New:** charts, graphs, tables, maps and process diagrams drawn by us (own work, so no licence question), with key points per picture |
| Retell Lecture | speaking after a recording (decision 3) | **New:** lectures of 60–90 s (Kokoro voices), with key points |
| Answer Short Question | speaking after a recording, right or wrong | Shared `short-answer-*` prompts (262 tagged `pte_academic`), read by Kokoro into short recordings |
| Summarize Group Discussion | speaking after a recording | **New:** discussions of 2–3 min between three voices, with key points and who said what |
| Respond to a Situation | speaking after a recording | **New:** PTE-style situations of up to 60 words, with the goal and the register expected (the shared `situation-01` is written for other exams) |
| Summarize Written Text | `WRITTEN_RESPONSE`, one sentence of 5–75 words | **New:** academic texts of 200–300 words. The shared `summary_one_sentence` sets (202, tagged `pte_academic`) are too short for the mock (median 82 words, at most 115); they stay as practice |
| Write Essay | `WRITTEN_RESPONSE`, 200–300 words | Shared `opinion_essay` and `discussion_essay` (tagged `pte_academic`) |
| R&W Fill in the Blanks | `MULTIPLE_CHOICE`, one per gap | **New:** academic texts of up to 200 words with 4–5 gaps, four options each |
| Multiple Choice, Multiple Answers (reading) | `MULTIPLE_CHOICE`, several right | **New:** academic texts of up to 350 words |
| Reorder Paragraphs | `ORDERING`, scored by pairs | **New:** 4–5 boxes from academic texts (the shared `sentence_order` sets order sentences, not paragraphs) |
| Fill in the Blanks (drag and drop) | `MATCHING`, one shared word list | **New:** texts of up to 80 words |
| Multiple Choice, Single Answer (reading) | `MULTIPLE_CHOICE` | Shared `academic_texts` (49 sets tagged `pte_academic`, 48 of them 110 words or fewer) |
| Summarize Spoken Text | listening `WRITTEN_RESPONSE`, 50–70 words | **New:** lectures of 60–90 s (a separate pool from Retell Lecture, so one test never plays the same one twice) |
| MC Multiple / Single, Highlight Correct Summary | listening `MULTIPLE_CHOICE` | **New:** recordings of 30–120 s |
| Fill in the Blanks (type in) | listening `FILL_BLANKS` | **New:** recordings of 30–60 s, transcript with gaps |
| Select Missing Word | listening `MULTIPLE_CHOICE` | **New:** recordings of 20–70 s whose last words are replaced by a tone |
| Highlight Incorrect Words | **new** engine (decision 5) | **New:** recordings of 15–50 s, transcript with 2–4 changed words |
| Write from Dictation | `DICTATION` | Shared dictation sets (145 tagged `pte_academic`) |

**One mock test, at the middle of each official range (65 questions):**

| Section | Items |
| --- | --- |
| Speaking | Read Aloud 6, Repeat Sentence 10, Describe Image 5, Retell Lecture 2, Answer Short Question 5, Summarize Group Discussion 2, Respond to a Situation 2 |
| Writing | Summarize Written Text 2, Write Essay 1 |
| Reading | R&W Fill in the Blanks 5, MC Multiple 2, Reorder 2, Drag and Drop 4, MC Single 2 |
| Listening | Summarize Spoken Text 1, MC Multiple 2, Fill in the Blanks 2, Highlight Correct Summary 2, MC Single 2, Select Missing Word 1, Highlight Incorrect Words 2, Write from Dictation 3 |

That is about two hours, as in the real exam.

## Content to create (draft, then review by a person)

To start the pool, about three tests' worth of each new type:

| Type | Amount |
| --- | --- |
| Describe Image | 15 pictures (bar, line, pie, table, map, process), drawn by us, with alt text and key points |
| Retell Lecture | 8 lectures, 60–90 s |
| Summarize Group Discussion | 6 discussions, 2–3 min, three voices |
| Respond to a Situation | 10 situations |
| Summarize Written Text | 8 texts of 200–300 words, with key points and a model sentence |
| Answer Short Question | recordings for the shared prompts used (no new text) |
| R&W Fill in the Blanks | 15 texts |
| MC Multiple Answers (reading) | 8 texts |
| Reorder Paragraphs | 8 sets |
| Fill in the Blanks (drag and drop) | 12 texts |
| Listening: SST 4, MC Multiple 8, FIB 8, HCS 8, MC Single 8, SMW 5, HIW 8 | recordings with Kokoro voices, several accents |

## Phases

1. **Profile and score conversion** (shared), with tests. **Done 2026-12-17.**
2. **Engine work:** integrated scoring (`alsoCounts`), speaking questions after a recording, recording that starts when a recording ends, Reorder scored by pairs, the Highlight Incorrect Words engine. Each generic, each with tests. **Done 2026-12-17**: `ExamTask.alsoCounts` and `listenFirst` (speaking `listen` slots, marked against the key written with the recording), ORDERING scored per pair when an item is worth more than one point, and the `SELECT_WORDS` engine (migration V37). Respond to a Situation uses written situation prompts (`speakingTask = situation`) shown on screen, not a recording.
3. **Content:** the new types above, with their gates; Kokoro audio built and checked. **Done 2026-12-17**: every amount in the table above, in `content/` (see `content/SOURCES.md`); 22 Answer Short Question recordings of the shared prompts. Describe Image is marked against the key points written with each chart (`speakingTask = retell` on a photo task). Recording lengths (Kokoro build): Retell Lecture 64–73 s, Summarize Group Discussion 81–116 s (three speakers), Summarize Spoken Text 63–65 s, Multiple Choice (listening) 23–57 s, Fill in the Blanks 25–35 s, Highlight Correct Summary 31–43 s, Select Missing Word 18–23 s, Highlight Incorrect Words 15–22 s. These are at the short end of Pearson's ranges (lectures up to 90 s, discussions up to 3 min, Summarize Spoken Text 60–90 s). Write Essay (200–300 words) and Summarize Spoken Text (50–70 words) are shown and scored with Pearson's lengths through the task's word range (`ExamTask.minWords`/`maxWords`), not the shared set's.
4. **Mock definition** (`PteAcademicMock`), listed in `MOCK_EXAMS` on the server and in the app, with a test that builds a whole test from the files in git. **Done 2026-12-17** (`PteAcademicMockTest`). The result counts 80 questions, not 65: each gap of the five Reading and Writing fill-in texts is scored, and counted, on its own.
5. **Real run** in the local QA harness: the flow rules, the per-question timers, audio playing once, the recording starting by itself, the result and the review; then the QA agent's review. **Done 2026-12-18**: every question type was taken in the browser, plus API runs with right, wrong and blank answers (right answers: overall about 60; speaking is low there only because one recording is sent for every answer). Fixed on the way: per-task speaking instructions, Read Aloud texts at B2–C1, the speaking time shown as 36 minutes, the microphone held until the recording has played, a used play button shown as "Played", the scroll reset between questions, the review naming each speaking task with what it was about, keys with two defensible answers, model summaries inside the word range, and distractors rewritten so the right answer is not the longest.

## Known gaps against the real exam (expected in the first version)

- Pearson's automated scoring is replaced by ours (Whisper and our speaking and writing scorers). The result is an estimate and says so.
- The overall score is an average (decision 7); Pearson's own formula is not published.
- No Personal Introduction.
- Recordings use generated voices; the real exam uses human voices with several accents.
- The test is taken at home, not at a test centre.
- Respond to a Situation shows the situation as text; the real exam plays it as a recording.
- Multiple Choice, Multiple Answers says how many answers to choose; the real exam does not.
- Some shared Reorder and reading texts are A2–B1, easier than the real exam.
- The Describe Image charts have no unit on the y-axis label.

## Follow-ups (not in this version)

- The shared `academic_texts` reading sets (also used by other exams) often make the right option the longest; rewrite those distractors.
- Longer recordings, closer to the middle of Pearson's ranges.

## What the owner does after the merge of each phase

- Phase 3: review the new content in the dashboard (keys, key points, pictures), listen to the Kokoro audio, then import and publish it.
- Phase 4: check that the PTE card opens a test in production.
