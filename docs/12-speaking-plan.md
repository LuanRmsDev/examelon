# 12 — Speaking feature plan

Status: **implemented** in one pull request (the plan below was kept; the differences are listed at the end). Follows `docs/engineering/new-feature-checklist.md`; the section numbers below match it.

## Decisions already made (with Luan)

| Question | Decision |
| --- | --- |
| First slice | **Read aloud** and **Speak on a topic**. Listen & repeat already exists and stays as it is. |
| AI feedback | **No LLM yet.** The feedback sits behind an `AnswerEvaluator` port, so an LLM adapter can be added later without touching routes or screens. |
| Recordings | **Not stored.** The audio is analysed and thrown away. We keep the transcript and the scores (the history, SPK-15, shows text and scores; it cannot replay audio). |

Consequence: the "improved model answer" and the grammar/coherence feedback (SPK-09, SPK-10, most of SPK-08) wait for the LLM adapter. The slice ships what can be measured honestly without one, and says so on screen.

## Requirements covered

| Id | In this slice? |
| --- | --- |
| SPK-01 recording with prep and response timers | Yes |
| SPK-02 core task types | Read aloud and Speak on a topic only |
| SPK-04 speech-to-text | Yes (existing Whisper `Transcriber`) |
| SPK-05 fluency: rate, pauses | Rate and pauses yes; hesitations and self-corrections no |
| SPK-06 word-level pronunciation with model audio | Word-level match for Read aloud yes; **model audio no** (needs a licensed voice, see section 1) |
| SPK-08 vocabulary and grammar of the transcript | Vocabulary range only (distinct words, length); grammar waits for the LLM |
| SPK-09, SPK-10 coherence, model answer | No, LLM |
| SPK-11 score per criterion | Yes, on the internal 0–100 scale, labelled as an estimate |
| SPK-15 history | Yes, transcript and scores |

## 1. Product fit

- Skill-first: opened from Practice → Speaking. Exams served: Read aloud (PTE, SVAR), Speak on a topic (IELTS, DET, SVAR), tagged on each prompt, not split per exam.
- Scores are shown as **estimates** with the criteria that were measured. No exam-scale band (SPK-12 is P3).
- Content is original (written by us, kept in `content/speaking/`). No model-audio voice is shipped; if a TTS voice is added later it must be licence-checked (the macOS voices are development only).
- Recordings are personal data: held in memory only for the request, never written to disk beyond Whisper's temp file (deleted in `finally`, as today), never logged.

## 2. Content and its administration

- **Tables**: `speaking_prompts` (id, task_type `read_aloud|speak_topic`, text, title, level, exam tags, prep seconds, response seconds, status `draft|published|retired`, timestamps).
- **Dashboard screen**: a "Speaking" card on the Features hub: list with status and filters, create, edit, change status, delete.
- **Delete rule**: refuse while attempts reference the prompt; offer retire; the admin types the id.
- **Quality gate** in one class used by import, editor and loader: text length (read aloud 8–80 words, topic prompt 5–60 words), allowed task types, time limits (prep 0–60 s, response 10–120 s), id pattern `^[a-z0-9][a-z0-9-]{0,63}$`.
- **Bulk path**: `content/speaking/*.json` bundle and `POST /admin/speaking/import`, idempotent by id. Automation uses a scoped, expiring import token stored as a hash (same mechanism as `LISTENING_IMPORT_TOKEN_SHA256`).
- **Seed content**: 20 read-aloud passages (B1–C1) and 20 topic prompts, original, loaded as `draft`; the owner reviews and publishes.
- **Human review** before publishing: an admin must open the prompt preview; there is no answer key, but a typo in a read-aloud text makes the score wrong.
- **Audit actions**: `speaking.create|update|status|delete|import`, added to the audit filter.

## 3. Data

- `V8__speaking.sql` (forward-only, H2 compatible): `speaking_prompts`, `speaking_attempts` (id, user_id, prompt_id, transcript, duration_ms, scores as JSON, created_at; FK to prompts).
- `db/migration-postgres/V9__speaking_security.sql`: row level security on both tables, and `delete_own_account` extended to delete the learner's `speaking_attempts` in the same transaction. (RLS must be in the same version as the table in Postgres; if the existing pattern is one Postgres file per migration, use the matching number.)
- Prompt id from the client is matched against the strict pattern; an attempt can only reference a published prompt.
- Postgres differences: JSON column is `text` in H2 and `jsonb` only if a query needs it; otherwise store `text` and avoid the difference.

## 4. Backend (`server/.../speaking/`)

```
SpeakingRoutes.kt     HTTP only
SpeakingService.kt    rules: pick prompts, validate recording, score, save attempt
SpeakingRepository.kt port + db/SpeakingJdbcRepository.kt adapter
AnswerEvaluator.kt    port; RuleBasedEvaluator is the only adapter for now
SpeakingAdmin.kt      admin service (like ListenRepeatAdmin)
```

- `GET /speaking/prompts?type=&limit=&offset=` published prompts. Read aloud returns the text (the learner reads it); topic returns the prompt.
- `POST /speaking/prompts/{id}/attempt` WAV body in, `SpeakingFeedback` out. Auth required.
- `GET /speaking/attempts` the learner's own history (user id from the token only).
- `DELETE /speaking/attempts/{id}` own attempt (the learner can erase their text).
- **Scoring** (pure code in `shared/scoring/`, with tests):
  - Read aloud: existing `RepeatScoring` (word-level match, extra words), plus rate.
  - Topic: speech rate (words per minute), pause count and longest pause from the WAV energy (extend `WavAudio`, no new dependency), vocabulary range (distinct words / words, average word length), length versus the target. Each criterion 0–100, mapped to a CEFR-based band by thresholds that are marked **uncalibrated**.
  - Too little speech (under 5 words on a topic) returns "we could not hear enough" and is not saved.
- **Limits**: WAV up to 120 s (3.9 MB at 16 kHz mono 16-bit); the route reads at most `MAX + 1` bytes. **Caddy needs its body limit raised for this route** (today's is sized for 10 s clips). Whisper timeout raised from 30 s to 90 s for this route, same `scoringSlots` semaphore, so a busy server answers 503 with `Retry-After`.
- Rate limit: a new `speakingAttempts` entry in `RateLimits`, stricter than Listen & repeat (a long attempt costs more CPU).
- **CORS**: GET and POST only for learners; the admin editor uses PUT, PATCH and DELETE, already allowed since PR #69. Test with `Origin` set.
- No new environment variables: it reuses `WHISPER_MODEL` and `WHISPER_CLI`. Without them, attempts answer "unavailable", as Listen & repeat does.
- OpenAPI and `docs/engineering/security-review.md`: rows for 3 learner routes, the admin routes and the two tables.

## 5. Client (`composeApp/.../speaking/`)

- MVI: `SpeakingContract.kt`, `SpeakingViewModel.kt`, `SpeakingScreen.kt`, `SpeakingApi.kt`. Reuse `AudioRecorder`, `Wav` and the recording button; no new platform code.
- Flow: choose task (Read aloud / Speak on a topic) → prompt → prep timer → record with response timer and a stop button → analysing → feedback → "Record again" / next prompt. Timers are in State so rotation does not reset them.
- Feedback screen: transcript (read aloud: the words coloured right/wrong), the criteria with scores, the fluency numbers, and one plain line: "Detailed grammar and coherence feedback is coming."
- History screen: list of attempts with date, task, scores; delete one.
- States: loading, no prompts yet (says what to do), error, offline, microphone denied.
- Route `SpeakingRoute`, `SpeakingHistoryRoute` and `WebAddress` entries `#/speaking`, `#/speaking-history`. Practice → Speaking opens it.
- Copy and look from `design-system/`; strings external.

## 6. Deploy and operations

- Merging deploys the backend and the web app. The migration runs on start.
- Owner must: (1) review and publish the seed prompts in the dashboard, (2) confirm the server has `WHISPER_MODEL` set and enough CPU for 60 s recordings, (3) raise the Caddy limit takes effect on deploy, nothing to do, (4) run the import command for the seed bundle (exact command goes in the PR).
- Not verifiable before deploy: real Whisper time for a 60 s answer on the production machine.

## 7. Tests

- Shared: scoring tests (empty, filler only, very fast, very slow, long pauses, extra words).
- Server: route tests for each endpoint (401 without a token, validation, happy path, rate limit, 503 when busy, 400 for a non-WAV), with `Origin` and the CSRF header on admin writes; repository tests on H2; service unit tests with a fake `Transcriber`.
- Client: ViewModel reducer tests; smoke run in headless Chrome against a mock API.

## 8. Pull requests (one concern each)

1. Shared scoring + `WavAudio` pause analysis + tests.
2. Backend: migration, repository, service, learner routes, tests, security review rows.
3. Admin: editor, import, seed content (content-only commit labelled).
4. Client: screens, history, navigation, web address.

## What changed from the plan while building it

- One pull request instead of four, as asked.
- Whisper's timeout is not a fixed 90 s: it is 30 s for short clips as before, and grows with the length of the audio above 15 s (1.5 times the length plus 30 s, so about 3.5 minutes for two minutes of speech).
- The migrations are `V8__speaking.sql` (both databases) and `migration-postgres/V9__speaking_security_and_account_deletion.sql`.
- Added `GET /v1/speaking/attempts/{id}` (one attempt with its full feedback) next to the list and the delete.
- The bundle import takes a JSON body (there is no audio), at most 500,000 bytes and 200 prompts, and accepts the same import token as Listening (`LISTENING_IMPORT_TOKEN_SHA256`).
- The seed bundle has 40 prompts (20 read aloud, 20 topics), checked by `SpeakingContentFileTest`.
- The client's history screen lists and deletes attempts; it does not open the stored feedback yet.

## Risks and open points

- Whisper on one CPU may take longer than the recording; the 90 s timeout and the busy answer are the guard. If it is too slow, limit Speak on a topic to 60 s.
- Without an LLM, the topic feedback is mostly numbers. That is honest but thin; the LLM adapter is the next step and needs a provider decision.
- CEFR thresholds are guesses until there is real data; the screen says "estimate".

## Slice 2: more task types

Added after the first slice, on the same tables, gate, import and dashboard. Chosen so each major exam has tasks that look like its own, and all of them can be scored honestly without an LLM or images.

| Task | Wire name | Resembles | Scoring |
| --- | --- | --- | --- |
| Read aloud | `read_aloud` | PTE, Duolingo, SVAR | word match against the text, plus fluency |
| Speak on a topic | `speak_topic` | IELTS, TOEFL, Duolingo, SVAR | fluency, vocabulary, amount |
| Interview question | `interview` | IELTS part 1, TOEFL interview, Cambridge | as a topic, short answer time, no preparation |
| Cue card | `cue_card` | IELTS part 2, Cambridge long turn | as a topic, 1 minute to prepare, up to 2 to speak |
| Situation | `situation` | TOEIC Speaking, Cambridge, Duolingo | as a topic |
| Short answer | `short_answer` | PTE, SVAR | right or wrong against accepted answers |
| Opposites | `opposite` | SVAR | right or wrong against accepted answers |
| Sentence build | `sentence_build` | SVAR | word match against the model sentence, plus fluency |
| Re-tell | `retell` | PTE, SVAR | key ideas covered, fluency, vocabulary |

- **Answer key.** A new `answers` column (migration V10) holds the accepted answers, the model sentence or the key ideas (`what it says :: keyword|another`). It never reaches a learner before they answer; the feedback then carries `correct` and `answerKey`.
- **Gate.** `SpeakingContent.RULES` gives each task its word range, answer count and times. A sentence build must use exactly the words of its parts.
- **Not built: describe an image** (PTE, Duolingo, Cambridge). It needs licensed images and somewhere to host them. Listen-and-repeat already exists as its own feature.
- **Old apps.** A history that holds a new task type cannot be read by an app that does not know it yet (the enum is closed). Web users get the new version on the next load.
- **Content.** About 940 prompts for the new types, original, B1 to C1 mostly (the quick drills include A2). More batches follow the same files.
