# Exercise content (grammar and vocabulary)

The `*.json` files here are the source of truth for the exercise sets: `grammar-NN.json` and `vocabulary-NN.json` , `reading-NN.json` (a passage per set; 25 sets a file) `listen-write-NN.json` (items with `audioClipId`, a Listen & repeat clip), `read-write-NN.json` (a passage and a written task per set) and `writing-NN.json` (one written task per set; a `WRITTEN_RESPONSE` item with `minWords`, `maxWords`, content points in `key.slots` and a model answer in `key.correct`). A set is about ten questions on one topic at one level, tagged with the exams whose tests have tasks like it. It is plain text, written for Examelon (not copied from an exam or a book), and kept in git. There is nothing to upload to R2: sets have no audio.

Each question has an `engine` (`MULTIPLE_CHOICE`, `FILL_BLANKS`, `ORDERING`; `TRUE_FALSE_NG` and `MATCHING` are used by Reading), its `key` and an `explanation`. The key and explanation are **never sent to the app before the learner submits**. Typed gaps list every accepted answer; ordering lists the right order of the piece ids (more accepted orders can go in `key.slots`).

The quality gate is `ExerciseContent.kt`; the import, the dashboard editor and publishing all run it, and `ExerciseContentFileTest` runs it over every file here, checks ids and questions are unique and that there are more than 1,000 questions, so a bad edit fails the build. Each file stays under the import limits (100 sets, 400,000 bytes).

Review the content before you publish: a wrong key hurts a learner who trusts it.

## Loading it

Imports are all-or-nothing and idempotent: importing again updates a set and keeps its status. New sets start as **drafts**.

- **From the dashboard:** Features → Grammar, Vocabulary, Reading or Writing → Import JSON files (you can pick several).
- **From a script**, with the import token (the same `LISTENING_IMPORT_TOKEN_SHA256` setting as the other features):

```sh
curl -sS -X POST "https://api.examelon.app/admin/api/exercises/import" \
  -H "Authorization: Bearer $IMPORT_TOKEN" -H "Content-Type: application/json" \
  --data-binary @content/exercises/grammar-01.json   # repeat for each file
```

Then open the feature on the dashboard, read the sets (Open shows every question, key and explanation) and publish: the list filters by skill, level and status, and publishes a filtered selection in one step.
