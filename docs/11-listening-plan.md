# 11 — Listening feature plan

Status: **proposal, 2026-11-30**. Covers LIS-01…07 (Phase 1) and adds a second track, **Watch & Learn** (TV clips), that is not in the requirements yet.

Two tracks, one engine:

1. **Listening practice tests** — questions on audio, laid out like each target exam's Listening section.
2. **Watch & Learn** — short clips of real TV/video with captions and small tasks, only from content we are legally allowed to redistribute.

## What already exists (and we reuse)

| Piece | Where | Reuse |
| --- | --- | --- |
| Skill-first navigation, Practice and Tests screens | `PracticeScreen.kt`, `TestsScreen.kt` | "Listening" tile and the 10 exam cards already exist; they open nothing yet |
| Audio catalog: Postgres table + R2 + CDN, API, admin upload | `clips` (V1, V3), `ClipRepository`, `ListenRepeatAdmin`, `cdn.examelon.app` | Same storage pattern, new tables |
| Audio player with cache on Android, iOS, web | `audio/Audio.kt` + platform actuals | Extend with speed and replay limits |
| Exercise engine spec (engine types, task types, item schema, exam profiles) | `docs/06` | The contract. This plan implements its Listening rows |
| Exam tags and the shared task map | `docs/02`, `shared/Exam.kt` | Tagging and test blueprints |
| Admin dashboard with audit log | `server/admin` | Content review workflow (CMS-01…06) |
| Not existing | — | Video playback, any question/answer engine, attempts storage, TTS pipeline |

## Decisions I recommend (change any of them)

1. **Original content, never real exam content.** Past papers and "official" practice tests are copyrighted. We write our own scripts in each exam's *format*. Items carry `authoring.source = original` (already in the item schema).
2. **Audio from open-source TTS, generated offline, human-reviewed.** Keeps cost at zero and matches CMS-03. Generate on the dev machine with Piper or Kokoro (Apache/MIT-style licences, check each voice model's licence), upload through the existing admin/R2 path. Cloud TTS free tiers are a fallback for accents the open models lack.
3. **One generic engine, exams are blueprints.** A test is a JSON "exam profile" that references task types. Adding an exam is content and config, not code (as `docs/06` already intends).
4. **Watch & Learn is self-hosted in R2, not embedded from YouTube.** Embeds bring ads, "related videos" and licence labels we do not control. R2 egress is free.
5. **Licence allow-list: public domain, CC0, CC BY.** Reject NC and ND: Phase 4 has a premium plan, so "non-commercial" is a trap, and ND forbids adding captions.
6. **Do not invent official scores.** Practice tests show raw score, CEFR estimate on our internal scale, and weak task types. Official-band estimates wait for sourced concordance tables (rule in `docs/02`).

## Track 1 — Practice tests per exam

### What each exam's Listening looks like (from `docs/02`)

| Exam | Format to mimic | Replays | Engine types needed | Wave |
| --- | --- | --- | --- | --- |
| IELTS (Academic + General share it) | 30 min, 4 parts (2 conversations, 2 monologues), 40 q: MCQ, form/note completion, matching, map labelling | once | `multiple_choice`, `fill_blanks`, `matching` | 1 |
| TOEIC L&R | Part 1 photographs, 2 question–response, 3 conversations, 4 talks; 100 q, ~45 min | once, no notes | `multiple_choice` (+ image) | 1 |
| Cambridge C1 Advanced | 4 parts, 30 q, ~40 min | **twice** | `multiple_choice`, `fill_blanks`, `matching` | 2 |
| TOEFL iBT (2026) | Choose a Response, Conversation, Announcement, Academic Talk; ~47 items, two-stage adaptive | once | `multiple_choice`; adaptivity later | 2 |
| PTE Academic | Dictation, Select Missing Word, Highlight Incorrect Words, MCQ, Fill in the Blanks, Highlight Correct Summary | mostly once **(verify)** | `dictation`, `highlight`, `fill_blanks` | 3 |
| Duolingo English Test | Listen and Type (3 plays); Interactive Listening later | up to 3 | `dictation` | 3 |
| SVAR | Listening comprehension (workplace conversation + MCQ), spoken error identification | once | `multiple_choice`, audio options | 3 |
| Cambridge B2 First, C2 Proficiency | Same family as C1 | twice | reuse C1 | **Verify format first**, then clone C1 |

Wave 1 is IELTS and TOEIC: the highest demand, plain multiple choice and gap fill, and between them they cover most task shapes. Because `listen_comprehension`, `choose_response` and `dictation` are shared across exams (shared task map in `docs/02`), one recording and question set can carry several exam tags: write once, tag many.

### Test modes

- **Practice mode:** unlimited replays, speed 0.75×/1×/1.25×, instant feedback per question, transcript with the answer span highlighted (LIS-05), explanation (LIS-06).
- **Exam mode:** the exam's replay rule (LIS-07), timer, no pause, no feedback until the end, then a review.
- **Mini tests** (one part, 5–10 min) and **full tests** (a whole section). Mini tests ship first: they are cheaper to author and fit a phone session.

### Content volume (honest sizing, solo)

Authoring is the real cost, not code. One IELTS-style test is 4 recordings and 40 questions. Target for launch: **2 full tests each for IELTS and TOEIC, 10+ mini tests per remaining exam**, grown by the admin dashboard. A script-to-published workflow with an LLM draft, then human review for naturalness and answer-key correctness, is the only way this is feasible. Each item gets `reviewedBy/reviewedAt` before it can be `published`.

### Accents (LIS-01)

Open TTS models cover US and UK well. Australian, Canadian and Indian English are weak or missing. Plan: US + UK from TTS at launch; for the others use CC0 Common Voice recordings (already how Listen & Repeat got its accents) for short items, and revisit TTS options later. Tag every item with `accent`; the filter shows only accents that have content.

### Data model (new Flyway migration, V6)

Same conventions as `clips`: plain SQL types, so tests run on H2 and production on Postgres, plus RLS in the Postgres-only migration like V2.

- `listening_passages`: id, task_type, accent, cefr_level, topic tags, transcript (with timestamped segments as JSON), audio_key, duration_ms, status (draft/in_review/published), authoring metadata, checksum.
- `listening_questions`: id, passage_id, engine_type, prompt, options (JSON), answer_key (JSON), explanation, evidence segment (start/end, for highlighting), order.
- `listening_tests`: id, exam code, title, mode (full/mini), blueprint (JSON: ordered passages, time limit, replay rule).
- `listening_attempts` and `listening_answers`: user id, test id, started/finished, per-question answer and correctness, time spent, replays used. Needed for progress (PRG-01…04) and the level rule (15 scored questions from ≥3 recordings, `docs/05`).

`shared/` gets the DTOs and a scorer (exact match, partial credit for multi-answer, per-gap for fill, word-level for dictation) so the app and the server score identically, like `RepeatScoring`. The server re-scores on submit: the client is never trusted for the result.

### API

`GET /listening/tests?exam=` · `GET /listening/tests/{id}` (answer keys **not** included) · `POST /listening/attempts` · `POST /listening/attempts/{id}/answers` · `POST /listening/attempts/{id}/finish` (returns score, per-question review with transcript, keys and explanations). Answer keys only leave the server after the attempt is submitted (or immediately in practice mode).

### App UI (Compose, all platforms)

Practice → Listening → pick **By exam** or **By task type**, filtered by accent and CEFR. A test runner screen: audio bar (play, replay counter, speed in practice mode), question card, progress, timer in exam mode. A review screen: score, per-question result, transcript with the evidence span highlighted, explanation. A "Target" tag on the user's chosen exam, as `TestsScreen` already shows. Reuse `AnswerOption`, `ProgressTrack`, `ListenButton`, `ExamHeader`.

## Track 2 — Watch & Learn (TV clips)

### Where clips may come from

Legal status must be checked **per item**, on the day we add it, and recorded. Candidate sources, best first:

| Source | Licence | Fit |
| --- | --- | --- |
| VOA Learning English and other US government video (NASA, etc.) | US federal works are public domain; some embedded third-party material is not | Made for learners, slow clear speech, captions. Best first source. Check each video for third-party inserts |
| Internet Archive, truly public-domain TV and films | Public domain, but archive.org's labels are often wrong | Classic shows suit listening to older and varied speech. Only items whose status we can justify (pre-1929 US, or documented non-renewal) |
| Blender open movies (e.g. *Tears of Steel*), Wikimedia Commons | CC BY / CC BY-SA | Little dialogue; Commons has talks and interviews. Attribution required |
| YouTube videos marked CC BY | CC BY, **as set by the uploader** | Large pool, but uploaders mislabel. Download and self-host only after manual check that the uploader owns the content |
| TED, Khan Academy, BBC Learning English | NC/ND or all rights reserved | **Excluded.** Not TV clips we can use |

Each clip gets a **licence ledger row**: source URL, licence, who verified it and when, attribution text, and a snapshot of the licence page. Clips with an unverifiable licence stay `draft`. A takedown switch (`active = false`) already exists in the pattern from `clips`, and a legal contact is needed in the privacy/terms pages.

### What the learner does with a clip

Clip length 1–3 min, 480p. Layers, from lightest to heaviest, so a user can pick effort:

1. **Watch with captions** (English captions, WebVTT, we author or verify them).
2. **Caption modes:** off, English, English only after playback, tap a word for definition.
3. **Loop a sentence** and slow it to 0.75×.
4. **Comprehension questions** after the clip (same engine as Track 1, so scoring and progress are shared).
5. **Dictation of a line** ("type what you hear", same `dictation` engine).
6. **Vocabulary and expressions** list per clip with the timestamp.

Everything beyond 1–2 is the same engine types as Track 1, which is the main reason to build the engine first.

### Technical gap: video playback

Audio exists on all platforms through expect/actual. Video does not. Needed: a `VideoPlayer` expect/actual (Android Media3/ExoPlayer, iOS AVPlayer through the Compose UIKit interop, web HTML `<video>`), with caption rendering done by our own overlay from the WebVTT (so caption modes work identically everywhere) and seek-to-segment for loops. This is the riskiest engineering item and is isolated in Phase 4 below. Fallback if it slips: ship Watch & Learn as **audio + transcript first** (same player we have), video after.

Storage: R2 free tier is 10 GB. At ~10–15 MB per 2-minute 480p clip, that is about 600 clips. Transcode with ffmpeg (H.264 + AAC, `faststart`) in a `tools/` script, like `tools/listen-repeat`.

## Delivery plan

Each phase is one or more PRs, shippable on its own.

| Phase | Deliverable | Rough size |
| --- | --- | --- |
| **0. Decisions** | Answer the open questions below. Verify B2/C2 format and replay rules marked "verify" in `docs/02`. Choose the TTS engine after a listening test of 3 candidates | 1–2 days |
| **1. Engine foundation** | V6 migration, DTOs and scorer in `shared/` with tests, repository and routes, answer keys hidden until submit. No UI yet | ~1 week |
| **2. Test runner + first content** | Runner and review screens, replay/speed rules, 1 mini test per wave-1 exam as a vertical slice, then Listening tile opens the hub. Admin: create/review passages and questions | ~1.5 weeks |
| **3. Content pipeline + wave 1/2 tests** | TTS script in `tools/listening/`, review workflow in the dashboard, full IELTS and TOEIC tests, then C1 and TOEFL | content-bound, ongoing |
| **4. Watch & Learn** | Licence ledger and ingest script, `VideoPlayer` on 3 platforms, captions overlay, comprehension + dictation tasks, 15–20 verified launch clips | ~2–3 weeks |
| **5. Wave 3 + integration** | PTE, DET, SVAR task types; feed attempts into the skill level (PRG-12) and recommendations by target exam | ~1 week |

Phase 3's content work runs in parallel with Phase 4's engineering.

## Testing and quality

- `shared` scorer: table-driven unit tests per engine type, including dictation edge cases (punctuation, case, numbers, contractions).
- Server: route tests with H2 as in `ApplicationTest`; a test that **no response before submit contains an answer key** (the most important security test of the feature).
- Content QA gate: a published item must have audio, transcript, answer key, explanation, evidence span, CEFR tag and reviewer. A script checks the whole catalog and runs in CI.
- Compose tests for runner state: replay counter, exam-mode lock, timer expiry.
- Manual check on a real phone for audio latency and caching, since web audio from the CDN may still need bucket CORS (open item from the audio migration).

## Risks

| Risk | Mitigation |
| --- | --- |
| Authoring volume overwhelms a solo developer | Mini tests first, LLM-drafted scripts with human review, ship growing content through the dashboard instead of releases |
| TTS sounds robotic or has wrong accents, hurting credibility for exam prep | Voice test in Phase 0; mix in real human recordings where licences allow; be explicit in the UI about which items are synthetic |
| A "public domain" or CC clip is not actually free | Ledger with evidence, per-clip manual check, `active` takedown flag, prefer US-government sources |
| Video on Compose iOS/web is awkward | Isolated phase with an audio-only fallback |
| Mimicking exams drifts from the real format | Keep `formatVersion` on each blueprint, re-verify against official pages before publishing, note the date |
| Whisper/API load on the 1-CPU VM | Listening needs no Whisper (objective scoring); only dictation is string comparison |

## Questions for you

1. **Order of exams.** Is IELTS + TOEIC the right first wave, or is your main audience on another exam (for example TOEFL, now that its format changed in January)?
2. **TTS quality bar.** Are you fine launching with synthetic voices for US/UK, or do you want human-recorded audio only (slower, more authentic)?
3. **Watch & Learn scope for the first release.** Audio + transcript fallback acceptable if video playback slips, or is video a must?
4. **Premium plans.** Will any of this be paid later? It affects licence choice only if you would accept NC content; I assumed no.
5. **Clips from YouTube CC BY.** Do you accept the manual per-clip verification effort, or keep to government and Internet Archive sources only at launch?
