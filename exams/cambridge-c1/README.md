# Cambridge C1 Advanced

Code `cambridge_c1_advanced`. Status: **first version built 2026-12-16** (profile, score conversion, mock definition, content). It passes the content gates; it needs its content loaded in production before it is offered, and a person must review every answer key first (the content is new and was checked only by software and a second reading). Official sources: Cambridge's C1 Advanced format page and "Understanding the Statement of Results, C1 Advanced" (2026); `docs/02-exams-reference.md` lists them.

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
- **This exam does not change the general level** (decided 2026-12-17). Its result reports nothing below B2, so it cannot place every learner: a 3-word Writing answer still came out as "Level B2", because the tasks are only B2 and C1. Only exams whose result covers A1 to C2 count (`ExamProfile.resultLevels`, here B2..C2; `docs/05`). The test is saved and listed in Progress as usual, and its result says it does not change the level.
- The items are drawn from B1, B2 and C1. B1 is there on purpose: the level estimator needs items below a learner's level to place them there, and without it every weak learner would be estimated as the lower half of B2.

## Where each part's questions come from

Defined in `server/domain/.../mock/cambridge/CambridgeC1Mock.kt` (`sources`). All of it is written for this exam and tagged `cambridge_c1_advanced`; nothing is shared with another exam. Every part draws one set (or recording) from its pool; the level of a part is fixed, as in the IELTS folder: the first part of each paper is B1 (so a weak learner can be placed below B2), the middle parts B2 and the long reading and the interview C1.

| Part | Source | Content |
| --- | --- | --- |
| Reading 1 Multiple-choice cloze | reading sets, topic `cambridge_multiple_choice_cloze`, level B1 | `content/exercises/reading-cambridge-multiple-choice-cloze.json`: 3 texts of 8 gaps |
| Reading 2 Open cloze | reading sets, topic `cambridge_open_cloze`, B2 | `reading-cambridge-open-cloze.json`: 3 texts of 8 gaps (fill-blanks, accepted variants) |
| Reading 3 Word formation | reading sets, topic `cambridge_word_formation`, B2 | `reading-cambridge-word-formation.json`: 3 texts of 8 gaps |
| Reading 4 Key word transformation | **grammar** sets, topic `cambridge_key_word_transformation`, C1 | `grammar-cambridge-key-word-transformation.json`: 3 sets of 6 (no passage, so they are grammar sets) |
| Reading 5 Multiple-choice text | reading sets, topic `cambridge_multiple_choice_text`, C1 | `reading-cambridge-multiple-choice-text.json`: 2 texts of about 450 words, 6 questions each |
| Reading 6 Cross-text matching | reading sets, topic `cambridge_cross_text_matching`, C1 | `reading-cambridge-cross-text-matching.json`: 2 sets of four short opinions, 4 questions each |
| Reading 7 Gapped text | reading sets, topic `cambridge_gapped_text`, C1 | `reading-cambridge-gapped-text.json`: 2 texts with 6 gaps and 7 sentences |
| Reading 8 Multiple matching | reading sets, topic `cambridge_multiple_matching`, B2 | `reading-cambridge-multiple-matching.json`: 2 sets of four sections, 10 statements each |
| Writing 1 Essay | writing sets, topic `cambridge_essay` | `writing-cambridge-essay.json`: 3 essay questions with a model answer each |
| Writing 2 | writing sets, topic `cambridge_part_two` | `writing-cambridge-part-two.json`: an article, a report and a review, with a model answer each |
| Listening 1 to 4 | recordings of task types `cambridge_extracts`, `cambridge_sentence_completion`, `cambridge_interview`, `cambridge_listening_matching` (the task type allows no digits) | `content/listening/listening.json`: two recordings per part (ids `cam-lN-01`, `-02`) |
| Speaking | the shared interview prompts (`speak_interview`) | shared `content/speaking`; nothing specific to this exam yet |

(Paths are relative to this folder.)

How the format was mapped onto the engines we have: gaps are `FILL_BLANKS` items with one gap each and every accepted spelling listed; the multiple-choice parts are `MULTIPLE_CHOICE`; Part 7 and Part 8 are one multiple-choice item per gap or statement (each repeats the same lettered options), so that the item count equals the real exam's question count.

## Plan and what is done

1. **Profile and score conversion** (done): `shared/.../exam/cambridge/`, with tests.
2. **Engine gaps** (done, and smaller than planned): no new item types were needed, because `FILL_BLANKS` with accepted variants covers open cloze, word formation and key word transformation. What was missing was **recordings that play twice**: the mock client treated every recording as play-once. It now counts plays per recording and lets a section's rule (`audioPlays`) decide (`feature/mocktest`).
3. **Mock definition** (done): `server/domain/.../mock/cambridge/CambridgeC1Mock.kt`, listed in `MOCK_EXAMS` in `Application.kt` and in `composeApp/.../navigation/AppNavigation.kt`. The result adds a `grade` to `MockScore` ("Grade B", "Level B2", "Below B2") and leaves `cefr` empty under 160.
4. **Content** (done, small): see the table. A test (`CambridgeC1MockTest`) builds a whole test from these files.
5. **Still to do:** review of every key by a person; load the content (below); grow the pools.

## Known gaps against the real exam

- **The pool is small.** Three sets per part for the first four parts and two for the rest, and two recordings per listening part: a learner sees repeats by the third or fourth test. Each part needs five to ten more.
- **Key word transformation is marked right or wrong.** The real exam gives two marks, one for each half of the answer. Here an answer is correct when it matches one of the accepted answers listed for the item.
- **Gapped text and multiple matching are lists of single questions.** Each question repeats the lettered options.
- **Texts and recordings are shorter than the real ones.** The multiple-choice reading texts run about 450 words (the real ones 550 to 700); the listening scripts run 1 to 3 minutes (the real ones up to about 3.5 for the monologue and interview) and have two voices at most; Part 4 has five speakers but only two voices are available, so voices repeat.
- **Writing Part 2** gives one task, not a choice of three, and is marked by the rules-based scorer, not an examiner.
- **Speaking is not the real structure.** It is eight interview-style questions recorded and marked by software; the real test is paired, with pictures and two examiners. A long turn on pictures needs images in exercises, and the collaborative task needs an AI partner.
- **Use of English counts as Reading.** One estimate (the paper's) feeds both components unless the test measures them apart, so Reading counts twice in the overall, as the two components do in the real average.
- As in every Examelon mock test, the learner cannot go back inside a section.
- Generated voices, not reviewed by a person.

## Content: loading and rebuilding

The texts, recordings and tasks were written for Examelon (our own work, no text from a real exam).

- Exercises (reading, grammar, writing): dashboard import or the import token (`docs/engineering/operations.md`), status `published`; locally `./gradlew :server:loadContent -Pexercises=<absolute folder>` (the folder `exams/cambridge-c1/content/exercises`).
- Listening: `tools/listening/build_kokoro_audio.py exams/cambridge-c1/content/listening OUT_DIR`, then `tools/listening/import.sh OUT_DIR published`. Listen before publishing.
- `./gradlew :server:test` runs the quality gates over this folder, and `CambridgeC1MockTest` builds a whole test from these files.
