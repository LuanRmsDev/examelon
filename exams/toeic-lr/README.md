# TOEIC Listening & Reading

Code `toeic_lr`. Status: mock test complete; needs the content loaded in production and the bucket's CORS policy (pictures) before it is offered. Official sources: the IIBC and ETS format pages and ETS's "Mapping the TOEIC Tests on the CEFR" (2025); `docs/02-exams-reference.md` lists them.

## The real exam, as modelled

| Section | Time | Questions | Parts (questions) | Adaptive |
| --- | --- | --- | --- | --- |
| Listening | 45 min | 100 | 1 Photographs (6), 2 Question-Response (25), 3 Conversations (39), 4 Talks (30) | No |
| Reading | 75 min | 100 | 5 Incomplete Sentences (30), 6 Text Completion (16), 7 Single Passages (29), 7 Multiple Passages (25) | No |

All multiple choice, one correct answer, no going back, each recording plays once. Part 2 shows only the letters A, B, C: the three answers are heard, not printed, as in the real part.

**Scoring.** Each section is estimated from the learner's CEFR level and put on ETS's 5 to 495 scale in steps of five, then added to 10 to 990. The level-to-score step uses the minimum score ETS recommends for each CEFR level (Listening A2 110, B1 275, B2 400, C1 490; Reading A2 115, B1 275, B2 385, C1 455; ETS 2025). Inside a level the score rises towards the next minimum. ETS calls its minimums guidelines and publishes no error range for them, so the range shown (plus or minus 35 per section) is ours. The real test converts the number of right answers with ETS's own equating; ours is an estimate, said so on the result. Code: `shared/.../exam/toeic/ToeicLr.kt` and its test.

## Where each part's questions come from

Defined in `server/domain/.../mock/toeic/ToeicMock.kt` (`sources`).

| Part | Source | Content |
| --- | --- | --- |
| 1 Photographs | recordings of topic `toeic_photographs`, each with a picture | `content/listening/listening.json`: 11 recordings (ids `toeic-ph-NN`), pictures in `content/images/` (CC0, each in `images/SOURCES.md`) |
| 2 Question-Response | recordings `toeic_question_response` | `content/listening/listening.json`: 40 recordings |
| 3 Conversations | recordings `toeic_conversation` | same file: 18 conversations, 3 questions each |
| 4 Talks | recordings `toeic_talk` | same file: 14 talks, 3 questions each |
| 5 Incomplete Sentences | shared grammar and vocabulary sets tagged `toeic_lr`, multiple-choice items only | shared `content/exercises` (about 700 items) |
| 6 Text Completion | shared reading sets, topic `text_completion`, tagged `toeic_lr` | shared (24 sets) |
| 7 Single Passages | shared reading sets, topics `emails_and_letters`, `notices_and_ads`, `workplace_documents`, tagged `toeic_lr`, multiple-choice items only | shared |
| 7 Multiple Passages | reading sets, topic `toeic_multiple_passages` | `content/exercises/reading-toeic-multiple-passages-01.json`: 6 sets of two or three documents, 5 questions each |

(Paths are relative to this folder, except where it says shared.)

## Known gaps against the real exam

- Part 1 has 11 photographs for 6 questions a test, all CC0 scenes and objects with few or no identifiable people. The real part shows more people doing things; the pool needs growing.
- The pool is small: a test draws 25 of 40 question-responses, 13 of 18 conversations and 10 of 14 talks, so a second test repeats a lot.
- Reading passages are shorter than the real ones (shared single passages average under 100 words); Part 6 has word-level gaps only (the real part also has "insert the sentence" questions); Part 7 has no text-message chains or charts.
- Part 3 has two speakers (the real part sometimes has three) and no questions about a graphic or about a speaker's intention; accents are US and UK only (the real test also uses Canadian and Australian).
- Talks last about 40 seconds; the real ones about a minute.
- The real Listening section is paced by the recording. Here the learner moves on when ready, inside the same 45 minutes.
- Generated voices, not yet reviewed by a person.

## Content: loading and rebuilding

- Exercises: dashboard import or the import token (`docs/engineering/operations.md`), status `published`; locally `./gradlew :server:loadContent -Pexercises=<absolute folder>`.
- Pictures: `content/images/<name>.jpg` (at most 600 KB, about 860 px wide), named in `listening.json` as `image` with `imageAlt`; `import.sh` sends the folder's `images/` too. Only CC0, public domain or our own work, with a row in `SOURCES.md`. Locally the CDN must send CORS headers for the web app.
- Listening: `tools/listening/build_kokoro_audio.py exams/toeic-lr/content/listening OUT_DIR`, then `tools/listening/import.sh OUT_DIR published`. An import takes at most 40 recordings, so split the folder in two. Listen before publishing.
- `./gradlew :server:test` runs the quality gate over this folder, and `ToeicMockTest` builds a whole test from these files.
