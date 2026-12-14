# TOEFL iBT (2026 format)

Code `toefl_ibt`. Status: mock test built (branch `mock-tests`, PR #99). Official source: ETS, `docs/02-exams-reference.md` lists it and marks what is still to verify.

## The real exam, as modelled

| Section | Time | Questions | Tasks (questions) | Adaptive |
| --- | --- | --- | --- | --- |
| Reading | 30 min | 50 | Complete the Words (10), Read in Daily Life (15), Read an Academic Passage (25) | Yes, two stages |
| Listening | 29 min | 47 | Listen and Choose a Response (8), Conversation (12), Announcement (12), Academic Talk (15) | Yes, two stages |
| Writing | 23 min | 12 | Build a Sentence (10), Write an Email (1), Write for an Academic Discussion (1) | No |
| Speaking | 8 min | 11 | Listen and Repeat (7), Take an Interview (4) | No |

Rules the app enforces: sections in this order, each with its own clock (kept by the server), no going back, each recording plays once. The split of questions between tasks inside Reading is our modelling (ETS publishes section totals); the stage split is half and half.

**Scoring.** Each section is reported on the 1–6 scale in half-point steps, aligned to CEFR (1–1.5 A1, 2–2.5 A2, 3–3.5 B1, 4–4.5 B2, 5–5.5 C1, 6 C2); the overall is the mean of the four, rounded to the nearest 0.5, shown as a range of plus or minus 0.5. The 0–120 scale is deliberately not implemented (the conversion is unverified). Code: `shared/.../exam/toefl/ToeflIbt.kt` and its test.

## Where each task's questions come from

Defined in `server/domain/.../mock/toefl/ToeflMock.kt` (`sources`).

| Task | Source | Content in this repo |
| --- | --- | --- |
| Complete the Words | reading sets, topic `complete_words` | `content/exercises/reading-toefl-complete-words-01.json` (24 sets, generated blanks) |
| Read in Daily Life | reading sets, topics `notices_and_ads`, `emails_and_letters`, `workplace_documents` | shared `content/exercises` |
| Read an Academic Passage | reading sets, topics `academic_texts`, `news_and_features` | shared `content/exercises` |
| Build a Sentence | grammar ordering items, topic `build_sentence` | `content/exercises/grammar-toefl-build-sentence-01.json` (24 sets) |
| Write an Email | read-and-write sets, topic `email_to_friend` | shared |
| Write for an Academic Discussion | writing sets, topic `academic_discussion` | shared |
| Listening, 4 tasks | listening recordings, task types `toefl_choose_response`, `toefl_conversation`, `toefl_announcement`, `toefl_talk` | `content/listening/listening.json` (42 recordings, 84 questions) |
| Listen and Repeat | listen-and-repeat clips, short to long (generated voices are preferred when the catalogue has them) | shared clips; needs the speech recognizer on the server and at least 7 clips |
| Take an Interview | interview prompts | shared `content/speaking` |

(Paths above are relative to this folder, except where it says shared.)

## Known gaps against the real exam

- Reading passages are shorter than the real ones, and the "academic" sets include heading-matching questions that TOEFL does not use.
- Talks are about one minute; the real ones are about two.
- The listening pool is small: one test uses about half of it, so repeat tests show repeats.
- Writing and Speaking are marked by software only; the real exam also uses trained raters (the result says so).
- Not in production until the server has the listen-and-repeat clips, the interview prompts and a speech recognizer; `GET /v1/mock/exams` says what is missing.

## Content: loading and rebuilding

- Exercises: dashboard import, or the import token (`docs/engineering/operations.md`); locally `./gradlew :server:loadContent -Pexercises=<absolute folder>` (also `-Pspeaking=`, `-Pclips`).
- Listening: the audio is built with Kokoro voices, not committed. `tools/listening/build_kokoro_audio.py exams/toefl-ibt/content/listening OUT_DIR`, then `tools/listening/import.sh OUT_DIR published` (or `./gradlew :server:loadListening -Pdir=OUT_DIR -PnoUpload` against a local database). Listen to it before publishing.
- `./gradlew :server:test` runs the quality gate over this folder (`ExerciseContentFileTest`, `ListeningBundleTest`).
