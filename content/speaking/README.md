# Speaking content

The `*.json` files here are the source of truth for the Speaking prompts: `speaking.json` (the first 40), `read-aloud-NN.json` and `topics-NN.json`, and one family of files per newer task type (`interview-`, `cue-card-`, `situation-`, `short-answer-`, `opposites-`, `sentence-build-`, `retell-`). Each file stays under the import limits of 200 prompts and 400,000 bytes (Read aloud and Speak on a topic). It is plain text, written for Examelon, and kept in git. Recordings from learners are never stored, so there is no audio here.

Every prompt follows the quality gate in `SpeakingContent.kt`: ids are lowercase letters, digits and hyphens, and each task type has its own word range and times (`SpeakingContent.RULES`). Read aloud needs at least half a second per word.

The quick tasks carry an `answers` list, the **answer key**, which the server never sends before the learner has answered: short answer and opposite list the accepted answers (add the digit form of a number too), sentence build lists the correct sentence (the `text` holds its parts in scrambled order, separated by ` / `, and the gate checks they use exactly the same words), and re-tell lists key ideas written `what it says :: keyword|another keyword`. The text of a re-tell is shown for `prepSeconds` and then hidden. `SpeakingContentFileTest` runs the gate over every file, checks ids and texts are unique and that there are at least 1,000 prompts, so a bad edit fails the build. The app has no cap on the total: the database is the only limit, and learners receive a small random batch at a time.

All prompts are **original** (not copied from an exam or a book). Review the text before you publish: a typo in a Read aloud passage changes the score.

## Loading it

Imports are all-or-nothing and idempotent: importing again updates a prompt's text and keeps its status. New prompts start as **drafts**; learners see nothing until you publish.

- **From the dashboard:** Features → Speaking → Import (you can pick several files at once).
- **From a script**, with the import token (see `tools/listening/README.md` for how the token is made; it is the same `LISTENING_IMPORT_TOKEN_SHA256` setting):

```sh
curl -sS -X POST "https://api.examelon.app/admin/api/speaking/import" \
  -H "Authorization: Bearer $IMPORT_TOKEN" -H "Content-Type: application/json" \
  --data-binary @content/speaking/read-aloud-01.json   # repeat for each file
```

Then open Features → Speaking, review, and publish: the dashboard filters by status, task and level, and can publish a filtered selection in one step.
