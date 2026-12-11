# Speaking content

The `*.json` files here are the source of truth for the Speaking prompts (`speaking.json` is the first 40; `read-aloud-NN.json` and `topics-NN.json` hold about 1,000 more, split so each file stays under the import limits of 200 prompts and 400,000 bytes) (Read aloud and Speak on a topic). It is plain text, written for Examelon, and kept in git. Recordings from learners are never stored, so there is no audio here.

Every prompt follows the quality gate in `SpeakingContent.kt`: ids are lowercase letters, digits and hyphens; Read aloud texts are 8 to 80 words and the time allowed is at least half a second per word; topics are 5 to 60 words. `SpeakingContentFileTest` runs the gate over every file, checks ids and texts are unique and that there are at least 1,000 prompts, so a bad edit fails the build. The app has no cap on the total: the database is the only limit, and learners receive a small random batch at a time.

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
