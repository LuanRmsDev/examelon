# IELTS Academic

Code `ielts_academic`. Status: **first version, 2026-12-15; content grown to three per part the same day.** The mock test is built (profile, band estimate, definition, content) and passes the content gates; it needs the content loaded in production before it is offered, and it needs more content before repeats stop being noticeable. Official sources: the British Council, IDP and Cambridge pages on the test format, and the IELTS organisation's "IELTS and the CEFR" page; `docs/02-exams-reference.md` lists them.

## The real exam, as modelled

| Section | Time | Questions | Parts | Audio |
| --- | --- | --- | --- | --- |
| Listening | 30 min | 40 | 1 Everyday conversation, 2 Everyday talk, 3 Academic discussion, 4 Academic lecture (10 each) | plays once |
| Reading | 60 min | 40 | 3 passages (13, 13, 14 questions) | none |
| Writing | 60 min | 2 tasks | Task 1: describe data (at least 150 words); Task 2: essay (at least 250 words) | none |
| Speaking | 11 to 14 min (we allow 14) | 3 parts | Interview, long turn, discussion | none |

**Scoring.** Each section is reported as a band from 0 to 9 in half bands; the overall band is the mean of the four, rounded to the nearest half band (a mean ending in .25 rounds up to .5, one ending in .75 up to the next whole band). The real test turns the number of right answers into a band with its own tables, and trained examiners mark Writing and Speaking. Ours is an estimate: the learner's CEFR level for the section is put on the bands that line up with it, and the position inside the level picks the band. The result is shown with half a band either side, which is our own range.

**Band to CEFR.** From the IELTS organisation's page "IELTS and the CEFR": 8.5 and above is C2 (8.0 is borderline), 7.0 to 8.0 C1, 5.5 to 6.5 B2, 4.0 to 5.0 B1, 3.0 to 3.5 A2. IELTS says its bands never match the CEFR's boundaries exactly. **(verify)** The chart on that page is an image that we could not read in text; the A1 range (up to 2.5) is the one commonly published. Check it against the image before relying on the lower bands. Code: `shared/.../exam/ielts/IeltsAcademic.kt` and its test.

## Where each part's questions come from

Defined in `server/domain/.../mock/ielts/IeltsMock.kt` (`sources`). All of it is written for this exam and tagged `ielts_academic`; nothing is shared with another exam.

| Part | Source | Content |
| --- | --- | --- |
| Listening 1 to 4 | recordings of task types `ielts_part_one`, `_two`, `_three`, `_four` (the task type allows no digits) | `content/listening/listening.json`: three recordings per part (ids `ielts-lN-01` to `-03`), 10 questions each (gap fill and multiple choice) |
| Reading, passages 1 to 3 | reading sets of topics `ielts_passage_1`, `_2`, `_3` | `content/exercises/reading-ielts-passage-N.json` and `-N-more.json`: three passages per slot (630 to 720 words), 13, 13 and 14 questions each (true / false / not given, sentence completion, multiple choice) |
| Writing Task 1 | writing sets of topic `ielts_task_1` | `content/exercises/writing-ielts-task-1.json`: 3 tables to describe, each with a model answer |
| Writing Task 2 | writing sets of topic `ielts_task_2` | `content/exercises/writing-ielts-task-2.json`: 4 essay questions (opinion, discussion, problem and solution, two-part), each with a model answer |
| Speaking | the shared interview prompts (`speak_interview`, 8 questions) | shared `content/speaking`; nothing specific to this exam yet |

(Paths are relative to this folder.)

## Known gaps against the real exam

- **The pool is three per part.** A test draws one passage per reading slot and one recording per listening part, so a learner sees repeats by the fourth or fifth test. Each part needs five to ten more. This is still the biggest gap.
- **Passages and recordings are shorter than the real ones.** Passages run 630 to 720 words (the real ones 700 to 900); recordings run about 2 to 3 minutes (the longest, the lectures, about 3) (the real ones 5 to 8). The listening scripts have two voices at most (the real Part 3 can have four).
- **Question types.** Reading and Listening use gap fill, true / false / not given and multiple choice. Matching headings, matching information, diagram labelling and map questions are not there yet (the matching engine exists; the content does not).
- **Speaking is not the real structure.** The real test has three parts (interview, a one-minute talk on a cue card after a minute's preparation, a discussion), with a live examiner. Here the section is eight interview questions, recorded and marked by software. A cue-card task (the `cue_card` speaking task exists) needs a preparation timer in the mock flow.
- **Writing Task 1 has tables only.** The real task also shows line and bar graphs, pie charts, maps and processes, which need pictures; exercise sets cannot carry an image yet (listening recordings can). Task 2 is meant to count for twice as much as Task 1, and the estimate does not weigh them differently.
- **Moving between questions.** The real Reading and Writing let the learner go back and forth inside the time; here, as in every Examelon mock test, they cannot go back. The Listening recording is not paced as in the real test.
- Generated voices, not reviewed by a person. The data in the Writing Task 1 tables is made up for practice.

## Content: loading and rebuilding

The recordings, the passages and the writing tasks were written for Examelon (our own work, no text from a real exam).

- Exercises (reading, writing): dashboard import or the import token (`docs/engineering/operations.md`), status `published`; locally `./gradlew :server:loadContent -Pexercises=<absolute folder>`.
- Listening: `tools/listening/build_kokoro_audio.py exams/ielts-academic/content/listening OUT_DIR`, then `tools/listening/import.sh OUT_DIR published`. Listen before publishing.
- `./gradlew :server:test` runs the quality gates over this folder, and `IeltsMockTest` builds a whole test from these files.
