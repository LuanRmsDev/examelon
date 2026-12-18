# Exams

One folder per exam, named by its exam code with hyphens (`toefl-ibt` is the code `toefl_ibt` used in the app and the API). Open the folder to find everything about that exam: how the real exam works, how Examelon models it, what content it needs, what is missing.

| Exam | Folder | Mock test |
| --- | --- | --- |
| TOEFL iBT (2026 format) | [`toefl-ibt/`](toefl-ibt/README.md) | Built. Needs speaking content loaded in production. |
| TOEIC Listening & Reading | [`toeic-lr/`](toeic-lr/README.md) | Built, including Part 1 (pictures); content still to load in production. |
| IELTS Academic | [`ielts-academic/`](ielts-academic/README.md) | First version built; three passages and three recordings per part, which need loading and growing. |
| Cambridge C1 Advanced | [`cambridge-c1/`](cambridge-c1/README.md) | First version built (profile, score on the Cambridge scale, mock definition, a small pool of content); needs review and loading in production. |
| PTE Academic | [`pte-academic/`](pte-academic/README.md) | First version built 2026-12-17 (format and scoring from Pearson's July 2025 score guide): all 21 scored question types, content in `pte-academic/content/`. |
| SVAR | not started | Planned after PTE (`docs/15-mock-tests-plan.md`). |

The cross-exam reference (all exams side by side, with sources) stays in [`docs/02-exams-reference.md`](../docs/02-exams-reference.md); the plan for the mock tests is [`docs/15-mock-tests-plan.md`](../docs/15-mock-tests-plan.md).

## What lives in an exam's folder

```
exams/<exam>/
  README.md              the real format (sections, timing, scoring), how Examelon models it, content map, known gaps, how to load it
  content/exercises/     practice sets that ONLY this exam uses (same JSON as content/exercises)
  content/listening/     listening recordings that ONLY this exam uses (listening.json; the audio is built, not committed)
```

Content that several exams use (general grammar, vocabulary, reading, speaking prompts) stays in `content/`, tagged with the exams it serves in each set's `exams` field. It is not copied into exam folders: a copy would drift, and moving it into one exam would make the others depend on that exam.

## How exams stay independent

- **Code.** Each exam owns three small things and nothing else: its profile and score conversion in `shared/.../exam/<exam>/`, its mock definition in `server/domain/.../mock/<exam>/` (which task takes its questions from where, and how skills become its scale), and its folder here. `MockTestService` knows only the interface `MockExamDefinition`; it never names an exam. The one place exams are listed is `MOCK_EXAMS` in `server/.../Application.kt`.
- **Content.** Topic and task names that only one exam uses carry the exam's prefix (`toefl_conversation`), so two exams cannot take each other's sets by accident. Learners never see those codes: Practice shows the names in `shared/.../exercise/TaskTypes.kt`, where an exam's own listening type joins the shared one it is a kind of (`toefl_conversation` is listed under "Conversations and talks"). A new code needs an entry there; `ExerciseContentFileTest` fails without one.
- **Practice tests.** The recordings in `content/listening/` also reach Practice → Listening through the practice tests in the same `listening.json` (`tests`, a few recordings of one type each, titled by the task, never by the exam). Recordings with written answers or selected words stay in mock tests only (the import refuses them in a practice test).
- **No imports between exams.** An exam's package must not import another exam's package. If two exams need the same thing (a CEFR band table, a speaking scorer), it moves up into the generic code (`ExamProfile`, `LevelEstimator`, the scorers).

## Content must be copyright free

Use only public domain, CC0 or our own work: texts, pictures, audio and voices. Never copy from a real exam. Keep the source page, author and license of every outside asset next to it (for pictures, `content/images/SOURCES.md`), and check the license on the source page, not in a search result. CC0 does not cover people's privacy: prefer scenes and objects to identifiable faces. Voices are Kokoro-82M (Apache-2.0).

## Adding an exam

1. Copy `toefl-ibt/README.md` as the start of `exams/<exam>/README.md` and fill it from the official sources (`docs/02`).
2. `shared/.../exam/<exam>/`: the `ExamProfile` and the conversion to the exam's scale, with tests.
3. `server/domain/.../mock/<exam>/`: a `MockExamDefinition`. Add it to `MOCK_EXAMS`, and to `MockDifferencesTest`. Its `differences` tell the learner, on the start screen, how this test differs from the real exam and what it leaves out (marked by software, shorter texts, missing parts, a different order or pace, a small pool). Keep them in step with the README's known gaps: a change to one is a change to the other, in the same pull request.
4. Author the content that only this exam needs under `exams/<exam>/content/`. `./gradlew :server:test` checks it.
5. Check the flow rules in a browser (shared by every exam, so no exception per exam): Next appears only after an answer, or once the server has processed a spoken answer; the menu says "Exams".
6. Add the exam to `MOCK_EXAMS` in `composeApp/.../navigation/AppNavigation.kt` so its card opens the test.
