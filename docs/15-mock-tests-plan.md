# 15 — Mock tests (plan)

Status: **2026-12-14. Built: the mock test engine, TOEFL iBT, and TOEIC Listening & Reading (with Part 1 pictures: image support added). IELTS Academic first version built 2026-12-15 (see `exams/ielts-academic/README.md`; the pool of content is small). Cambridge C1 Advanced first version built 2026-12-16 (see `exams/cambridge-c1/README.md`). Duolingo English Test first version built 2026-12-17, with the task rules it needed (see `exams/det/README.md`). PTE Academic first version built 2026-12-17, with integrated scoring, spoken answers to recordings and the select-words engine (see `exams/pte-academic/README.md`). Next: grow the content of each, then SVAR.** Each exam's own notes, content and gaps are in `exams/<code>/README.md`. One mock test per exam, built one at a time, each as close to the real exam as our content and engines allow: the same sections in the same order, the same time limits, the same rules (how many times audio plays, whether you can go back), the same kind of marking, and a result on the exam's own scale shown as an **estimate**.

This fills step 8 of [14-plans-limits-and-progress-plan.md](14-plans-limits-and-progress-plan.md) and `SIM-01` to `SIM-11` in [03-functional-requirements.md](03-functional-requirements.md). Exam facts are in [02-exams-reference.md](02-exams-reference.md); this file adds what the November and December 2026 research changed, and how to build it.

## Principles (already decided elsewhere; they bind this work)

- An Examelon score is **an estimate, never an official score** (`docs/README.md` rule 4). Every result shows a range and the notice on `/legal/disclaimer`.
- **Levels change only from tests.** A finished mock test feeds `ResultsService.record(kind = "mock", …)` like the placement test, so the Progress screen already shows it.
- **Nothing is stored beyond what the placement test stores:** the result, the level snapshot, and a **review** (answers, right answers, explanations, speaking transcript) until the account is deleted. No recordings, no written text outside the review. The privacy page already says this for tests; a mock test is a test.
- **Limits:** a mock test is a *test*: free users get one a day (the `TEST` counter, counted when it starts, refunded if the server fails to build it); premium has no cap.
- **Content is original or properly licensed**; exam names appear only to say what a test is modelled on, with the non-affiliation notice.
- **Every mock test says how it differs from the real exam, before it starts.** Each definition lists its `differences` (required by `MockExamDefinition`, checked by `MockDifferencesTest`): what is marked by software instead of people, what is shorter, missing or taken differently, in words a learner reads. The start screen shows them, with a line that the test is not supervised. When a gap in `exams/<exam>/README.md` changes, change the list in the same pull request.
- One exam at a time, one pull-sized slice per commit: engine first, then each exam.

## What the research found

Sources: ETS (TOEFL, TOEIC), British Council and Cambridge (IELTS), Cambridge English, Duolingo's 2026 Questions Guide, Pearson. Where official pages and prep sites disagree the official page wins and the item is marked **(verify)**.

| Exam | Sections and time | Items | Rules that shape a faithful test | Scale |
| --- | --- | --- | --- | --- |
| **TOEFL iBT** (since 21 Jan 2026) | Reading ~27–30 min, Listening ~25–29 min, Writing ~23 min, Speaking ~8 min. Total time quoted from about 70 minutes to 2 hours: **(verify)** | Reading ~50, Listening ~47, Writing 12, Speaking 11 | Reading and Listening are **two-stage adaptive** (module 1 the same for everyone, module 2 easier or harder). Writing: Build a Sentence, Write an Email, Write for an Academic Discussion. Speaking: Listen and Repeat, Take an Interview. Speaking and Writing are marked by people and software | 1–6 in half bands per section and overall, aligned to CEFR; 0–120 shown beside it until about 2028 |
| **IELTS Academic** | Listening 30 min (+10 to copy answers on paper; none on computer), Reading 60 min, Writing 60 min, Speaking 11–14 min | 40 + 40 + 2 tasks (150 and 250 words; Task 2 counts double) + 3 parts | Listening plays **once**; 4 parts; Reading 3 long texts (700–900 words each); Speaking is a live examiner | Bands 0–9 in halves; Listening and Reading raw score out of 40 converted to a band; Writing and Speaking by four criteria each |
| **TOEIC Listening & Reading** | Listening ~45 min, Reading 75 min; about 2 h in all (ETS quotes up to 2.5 h with admin) | 100 + 100 | Each recording plays **once**; no notes; 7 parts (photographs, question and response, conversations, talks; incomplete sentences, text completion, reading) | 5–495 per section, 10–990 total, from the raw score by an equating table |
| **Cambridge C1 Advanced** | Reading and Use of English 90 min, Writing 90 min, Listening ~40 min, Speaking 15 min per pair | 56 + 2 tasks + 30 + 4 parts | Listening plays **twice**; Use of English (word formation, key word transformation, gapped text); Part 4 key word transformation is marked 0–2 | Cambridge English Scale; 180–199 = C1, 200–210 = C2, 160–179 = B2 (official grade table) |
| **Duolingo English Test** | about 45 min graded + about 10 min ungraded samples | adaptive, about 45–60 | Fully adaptive, very short timed items; some types were dropped in 2025 **(verify)** | 10–160 overall and per subscore |
| **PTE Academic** | about 2 h in three parts: Speaking and Writing, Reading, Listening | 22 question types | Integrated skills; most speaking tasks are answered immediately after a beep with no replay | 10–90 |
| **SVAR** | 15–20 min, no pause | up to 38–45 | Speaking-only sequence, by accent version | Overall and six subscores, shown as percentiles |

**Concordances.** Mapping an Examelon result to an exam scale must use the exam owner's published concordance, written with its source (`docs/02`, "Mappings … MUST come from each owner's official concordance tables"). Known official tables to source before building each exam: TOEFL 1–6 to CEFR (ETS), IELTS band to CEFR (IELTS partners), TOEIC section score bands to CEFR (ETS), Cambridge grade to CEFR (above). DET and PTE concordances must be fetched from their own sites at build time. **Never** produce a number the table does not support; where the table is a band (for example 4.0–4.5) show the band.

## What we can reproduce, and what we cannot yet

Our content today (counted from `content/`): Grammar 62 sets / 531 items, Vocabulary 51 / 482, Reading 183 sets / 1,010 items (passages average **79 words, longest 115**), Listen & write 445 sets / 4,450 items (short spoken sentences), Read & write 1,027 and Writing 1,014 prompts (short stimuli), Speaking prompts (interview, cue card, read aloud, situation, short answer, sentence build, retell, topics), Listen & repeat clips (human and generated voices), Listening tests. Engines: multiple choice, true/false/not given, fill blanks, ordering, matching, dictation, written response, speaking scorers (pronunciation, fluency, accuracy).

| Real task | Do we have it? | Gap |
| --- | --- | --- |
| TOEFL Build a Sentence | Yes (ordering engine, Speaking sentence build) | none |
| TOEFL Listen and Repeat | Yes (our core feature) | none |
| TOEFL Take an Interview | Yes (interview prompts, speaking scorer) | none |
| TOEFL Write an Email, Academic Discussion | Yes (Read & write, Writing; rules-based scoring) | marking is a rules estimate, not an examiner |
| TOEFL Complete the Words | Partly (fill blanks in Reading and Vocabulary) | needs paragraphs with the second half of words missing (a content type to author) |
| TOEFL Read in Daily Life, Academic Passage | Partly (notices, emails; passages up to 115 words) | academic passages of about 200 words |
| TOEFL Listen and Choose a Response, Conversation, Announcement, Talk | Partly (sentence audio, listening tests) | longer conversations and talks (audio generation and review) |
| IELTS Reading (3 texts of 700–900 words) | **No** | 700+ word texts with matching headings, T/F/NG, gap fill, plus review |
| IELTS Listening (4 parts, once only, 30 min) | **No** | 4 recordings of 5–8 minutes (monologues and conversations) |
| IELTS Writing Task 1 (graph, table, process) | **No** | images or charts, and a marking model for Task 1 |
| IELTS Speaking (live examiner) | Partly | three-part AI interview is a new engine |
| TOEIC Part 1 (photographs) | **Yes**, 11 CC0 pictures | grow the pool; pictures need the CDN's CORS policy on web |
| TOEIC Parts 2–4, 5–7 | Partly | many short audio items; Part 5 is our grammar MCQ; Part 7 passages |
| Cambridge Use of English, long listening | **No** | key word transformation and word formation item types |
| DET adaptive item types | Partly (2026-12-17) | per-question timers, Highlight, marked-as-it-goes turns, photos and preparation time are built; adaptivity is two-stage, not continuous |
| PTE integrated tasks | Partly | summarize, describe image, retell lecture |

**So the order is by how well our assets fit**, not by popularity:

1. **TOEFL iBT (2026 format)** — every speaking and writing task type exists; the two-stage adaptive structure matches the "staged" engine we already planned; gaps are Complete the Words, longer academic passages and conversation audio, which can be authored.
2. **TOEIC Listening & Reading** — pure multiple choice, so the engine is easy; needs a large bank of short audio items and Part 7 passages.
3. **IELTS Academic** (Writing Task 2 and Speaking first; Reading and Listening once long texts and recordings exist).
4. **Cambridge C1 Advanced**.
5. **Duolingo English Test**, then **PTE Academic**.
6. **SVAR** (speaking only).

Content for a new test is authored as JSON in `content/` like everything else, goes through the existing quality gates, starts as `draft`, and **needs the owner's review before it is published** (a wrong key hurts a learner who trusts it). A mock test is only offered for an exam when it can be built to that exam's published item counts and times; otherwise the exam shows "coming soon" instead of a short imitation.

## Design

### Shared (`shared/`, pure Kotlin)

- `ExamProfile`: the exam code, its sections in order, and for each section its tasks. A **section** has: skill, time limit in seconds (the section timer, as the real exam has), whether you can go back, and how audio behaves (plays: 1, 2 or unlimited). A **task** has: task type (from `docs/06`), engine, number of items, CEFR mix, optional per-item seconds. Adaptive sections declare module 1 and the module 2 variants (easier, same, harder) and the rule that picks one.
- `ExamScore`: converts the evidence per skill to the exam's scale **using a table in code with its source in a comment**, returning a range. Unit tested against hand-worked cases.
- Profiles are data with a validator (counts add up, times are positive, every task type exists) and a test per exam, so a profile cannot drift from `docs/02`.
- **Task rules** (added 2026-12-17 for the Duolingo English Test; any exam may use them): a task can give each question its own seconds (`itemSeconds`) or each block a time of its own (`partSeconds`), both counted by the app on top of the section's clock the server keeps; play its recordings a different number of times from the section (`audioPlays`: 0 plays nothing, 99 is unlimited); count its written answers toward another skill (`writtenSkill`); mark each choice as it is made and show the right one (`feedback`, through `POST /v1/mock/{id}/sections/{n}/check`); play only each question's own stretch of a recording (`segments`, from the question's evidence span); and, in speaking, name the prompts it draws from (`speakingTask`), a preparation time (`prepSeconds`) or a photo (`photo`). A task drawn from shared practice sets can give its own `instructions`, shown in place of the set's (which speak of practice). A section tells the app when some of its questions play a different number of times or have their own time (`MockSectionInfo.playsVary`, `timedQuestions`), so the introductions say so. Each stage of an adaptive section starts with no answers, plays or marked choices: item ids repeat from one stage to the next.
- **Integrated rules** (added 2026-12-17 for PTE Academic; any exam may use them): a task's score can also count toward a second skill (`alsoCounts`), once in the totals; a speaking question can be a recording to answer (`listenFirst`): it plays once, then the preparation time runs and recording starts by itself, and the answer is marked against the key written with the recording (`speakingTask` `retell` for key points, `short_answer` for accepted answers), as a photo task can be; an ordering item worth more than one point is scored per adjacent pair; and `SELECT_WORDS` asks the learner to tap words of a text (Highlight Incorrect Words), scored right minus wrong, for mock tests only.

### Server

- `MockTestService`, generalizing `PlacementService` (the session store, "handed out" bookkeeping, scoring with the shared scorers, `ResultsService`, review). New: sections are **started** and **submitted** one at a time; the server records when a section started and accepts answers only until its limit plus a short grace, so the timer is enforced and a stopped clock cannot be used to think longer (placement's timer was only a rule of the app; a mock test's is a rule of the server).
- Routes: `POST /v1/mock/{exam}/start`, `POST /v1/mock/{id}/sections/{n}/start`, `POST /v1/mock/{id}/sections/{n}/submit`, `POST /v1/mock/{id}/sections/{n}/check` (a choice marked as it goes), `POST /v1/mock/{id}/speaking/{index}` (as placement), `POST /v1/mock/{id}/finish`. All behind the learner token, rate limited, the user from the token, `no-store`. A row in `security-review.md` and a migration only if new state is needed (a `mock_sessions` table with RLS, in `delete_own_account`, purged after two days, like `placement_sessions`).
- Writing is marked by the rules-based `WritingScoring`; speaking by the existing pronunciation, fluency and accuracy scorers. The result says which skills were marked by software and that a person would mark them in the real exam.

### Client (`feature/mocktest`, MVI)

- Exam list in Tests (cards from the profiles, with length and sections; premium or the daily test for the free plan).
- A **section screen** per section: instructions, the rules in plain words ("Audio plays once. You cannot go back."), a Start button, a section countdown that stays visible, a progress count, and a clear **end of section** step. Reuses the placement test's question components.
- A **result screen**: score on the exam's scale as a range, CEFR, per-section scores, what was marked by software, the estimate notice, a link to the review.
- A closed app mid-test: the session stays open until its limit; coming back resumes the current section with the time that is left, or ends the test if time is up (`SIM-11`).

## Testing each test

For every exam, before its commit:

1. **Unit tests**: the profile validator, the score conversion (including the edges of every band), the section timer rules (accepted before the limit, refused after it, grace).
2. **Server tests** (H2, as the placement tests): start, sections in order, late answers refused, one answer per item, another learner's session answers 404, limits, `403`/`429` shapes, the review is kept and the result is a `mock` result.
3. **Client tests**: the ViewModel across sections, timer expiry, resume.
4. **Real run**: the server and the web app locally (with the local API on and a throwaway database and fake sign-in, as in the 2026-12-13 session), a full test in a real browser from start to result, the Progress screen after it, and the review. On Android and iOS: the audio rules (once or twice) and the microphone.
5. **Content check**: the item counts, levels and times of the built test match the profile and `docs/02`; every key was reviewed.

## Risks

- **Fidelity needs content**, and content needs review. Counts are real constraints: TOEIC needs 200 items per test and enough tests that a learner does not see the same one twice.
- **Concordance tables change** (TOEFL's 0–120 comparison ends around 2028; PTE changed in 2025). Each profile carries its checked date and the owner's source.
- **Cost of speech scoring** on a single small server: a TOEFL speaking section is 11 clips; keep `scoringSlots` small.
- **A long test on a phone**: a two-hour test can be interrupted. The resume rule matters more than any screen.
- **Legal**: exam names only descriptively; no official logos; no claim that a result predicts an official score.
