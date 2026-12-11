# 13 — Exercises plan (Grammar, Vocabulary, Reading)

Status: **slice 1 built, 2026-12-11**: the exercise engine, Grammar and Vocabulary. **Slice 2, Reading, built the same day** (1,010 questions on 183 passages: notices, emails, workplace documents, news, academic texts with true/false/not given and matching headings, narratives and opinion, cloze texts, sentence ordering; route `ReadingRoute`, `#/reading`). **Slice 3, Writing** (1,014 tasks, 14 task types: opinion, discussion, advantages/disadvantages and problem/solution essays, short opinion, academic discussion post, personal response, article, proposal, summary of a text, table description, formal and informal letters, a sentence from two words; route `WritingRoute`, `#/writing`). **Slice 4, the two combined skills** (practice tiles "Listening & writing" and "Reading & writing"; routes `ListenWriteRoute` `#/listening-writing` and `ReadWriteRoute` `#/reading-writing`; skills `listen_write` and `read_write`, migration V14).
- *Listening & writing* (4,450 items in 445 sets) reuses the 2,256 CC0 Listen & repeat clips, so it needs no new audio and no new licence. An item points at a clip with `audioClipId`; the server turns it into the audio address (CDN or API path) and the import refuses a clip that is not in the catalog. Five task types: dictation (`DICTATION`, scored word by word like Listen & repeat, a spelling slip earns half a word), missing words (typed gaps), word order, which sentence did you hear (three one-word distractors found by similarity), and correct the text (two wrong words in the text). Tagged for DET (listen and type), PTE (write from dictation), IELTS and Cambridge listening, TOEIC and TOEFL. Summarise-spoken-text (PTE) and integrated TOEFL writing need long recordings: not built until licensed long audio exists.
- *Reading & writing* (1,027 tasks) uses `WRITTEN_RESPONSE` with a passage: one-sentence and short summaries (PTE, TOEFL, Cambridge), letter to the editor, two-views essay (Cambridge C1/C2), reply to a post (DET), report for a manager, email to a friend, opinion after reading, headline and summary, and email or report from a table. Sources: 64 topic articles, the Reading passages and generated tables. The articles are template-based; read them before promoting.

Engine `WRITTEN_RESPONSE`: the learner writes, the server assesses by rules (`WritingScoring`: length 30%, content points 30%, structure 15%, linking words 15%, variety 10%) and returns feedback lines, the score and a model answer. It is not an exam grade and does not read for meaning; an AI marker can replace the rules behind the same engine later. Model answers are outlines built from the topic data, not essays by a teacher. Covers GRV-01…03 (Phase 1) and the base of RDG-01…05.

## What it is

An **exercise set** is a short list of questions on one topic and level (a grammar point, a word family, a text). One generic engine, many exams: a set carries the exams whose tests have tasks like it (`exams`), and the app shows "Prepares for" on every card. Adding an exam's task type is content and tagging, not code, as `docs/06` intends.

| Piece | Where |
| --- | --- |
| API types, ordering scorer | `shared/.../api/Exercises.kt`, `scoring/ExerciseScoring.kt` (choice, typed and matching reuse `ListeningScoring`) |
| Tables, RLS, delete-account | `V11__exercises.sql`, `migration-postgres/V12__…sql` |
| Server | `server/.../exercises/`: gate (`ExerciseContent`), service, routes, admin, `JdbcExerciseRepository` |
| Dashboard | `admin/assets/exercises.js` (list, filters, publish selection, JSON editor, import) |
| App | `composeApp/.../exercises/`: contract, ViewModel, screen; routes `GrammarRoute`, `VocabularyRoute` (`#/grammar`, `#/vocabulary`) |
| Content | `content/exercises/*.json`, source of truth in git |

## Task map (what each exam needs, and what slice 1 covers)

| Shared task (`docs/02`) | Exams | Engine | Slice 1 |
| --- | --- | --- | --- |
| Incomplete sentences, grammar gap | TOEIC Part 5, Cambridge Use of English, SVAR | `MULTIPLE_CHOICE` | yes |
| Text completion, word formation, key word | Cambridge B2/C1/C2, TOEFL, DET | `FILL_BLANKS` | yes (typed gap) |
| Build a sentence | TOEFL iBT, SVAR | `ORDERING` | yes |
| Vocabulary in context, collocations, phrasal verbs, idioms, synonyms | all | `MULTIPLE_CHOICE` | yes |
| Workplace vocabulary | TOEIC, SVAR | `MULTIPLE_CHOICE` | yes |
| Academic vocabulary | TOEFL, IELTS Academic, PTE | `MULTIPLE_CHOICE` | yes |
| Complete the words (missing letters) | TOEFL, DET | `FILL_BLANKS` | next |
| Sentence transformation (key word) | Cambridge | `FILL_BLANKS` | next |
| True / false / not given, matching headings, matching information | IELTS | `TRUE_FALSE_NG`, `MATCHING` | engine ready, content with Reading |

## Content

More than 1,000 original questions in 113 sets, 25 topics (15 grammar, 10 vocabulary), levels A2 to C1. Sets that would have had fewer than five questions are folded into the nearest level, so C2 items sit inside C1 sets. Exam tags come from the level and the topic (`TOEIC` for workplace and grammar up to B2, Cambridge by level, `TOEFL`/`IELTS`/`PTE` for academic and linking). Growing it is adding lines to the text sources and rebuilding; the files in `content/exercises` are the output.

## Decisions

1. **Keys stay on the server.** The learner gets the key and the explanation in the result of the submit, never before. This is the same rule as Speaking's answer keys.
2. **Submit only, no per-question check, in slice 1.** Sets are short; the review after the last question carries every explanation. Per-question feedback (practice mode) and an exam mode with a timer are follow-ups (RDG-04).
3. **Random sets, filters, small pages.** Sets are served in a random order fixed by a seed, ten at a time, filtered by topic, level and exam. There is no cap in the app; the database is the limit.
4. **One table for every skill.** Reading adds a passage to the set and `skill = reading` (already allowed by the table).

## Not in this slice

- Progress and history screens (PRG-01…04). **Decision (2026-12-11): no attempt is stored at all** (no answers, no score), in any feature: `recordAttempts` is off on the server (`module(recordAttempts = false)`), so `GET /v1/exercises/history` is empty. Progress and history need a new decision first (what to keep, and the privacy text).
- Spaced repetition and flashcards (GRV-05, 06), personalised items from mistakes (GRV-04).
- Exam mode with a timer.
- An English definition on tap (RDG-07).
