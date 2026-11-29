# 07 — Technical architecture

This is a proposed architecture. It is a modern, multiplatform approach that can be refined before development starts.

## Overview

```mermaid
flowchart TB
  subgraph Clients
    M[Android / iOS<br/>Kotlin Multiplatform + Compose]
    W[Web / Desktop<br/>Compose Multiplatform or web client]
    A[Admin CMS<br/>web]
  end
  subgraph Backend["Backend API (Kotlin: Ktor or Spring Boot)"]
    AUTH[Auth]
    USR[Users & profile]
    CNT[Content engine<br/>question bank · exam profiles]
    ATT[Attempts & results]
    SCR[Scoring service]
    PRG[Progress & analytics]
    REC[Recommendations]
    TUT[Tutor]
    BIL[Billing]
    NOT[Notifications]
  end
  DB[(PostgreSQL)]
  OBJ[(Object storage<br/>audio, images, recordings)]
  Q[[Job queue]]
  subgraph AI["AI services (behind adapters)"]
    LLM[LLM]
    STT[Speech-to-text]
    PA[Pronunciation assessment]
    TTS[Text-to-speech]
  end
  M --> Backend
  W --> Backend
  A --> Backend
  Backend --> DB
  Backend --> OBJ
  SCR --> Q
  Q --> AI
  TUT --> AI
  CNT --> TTS
```

## Technology choices

| Area | Choice |
| --- | --- |
| Mobile clients | Kotlin Multiplatform + Compose Multiplatform (Android and iOS) |
| Web / desktop | Compose Multiplatform (Wasm/desktop) or a separate web client. Writing practice benefits from a desktop experience. |
| Backend | Kotlin with Ktor, one VM behind Caddy (HTTPS) on Oracle Cloud |
| Database | PostgreSQL on Supabase; schema versioned with Flyway |
| Object storage | Cloudflare R2 (S3-compatible, no egress fees). Content audio is public through a custom domain and written only by the server. User recordings are not stored: they are scored and discarded. If that changes they need a separate private bucket, signed URLs and consent (NFR-07) |
| Authentication | Supabase Auth: email and password today, Google and Apple later. The server verifies the access tokens against the project's public signing keys and holds no Supabase secret. It also checks that the token's session still exists in `auth.sessions` (one primary-key lookup per request), so a deleted account or a signed-out device stops working at once instead of when the token expires; if the database is unreachable it accepts the token |
| AI | LLM provider(s), speech-to-text, pronunciation assessment, text-to-speech |
| Async processing | A job queue for scoring and audio generation |
| Payments | Google Play Billing, App Store in-app purchase; a card processor for the web |
| Observability | Structured logs, metrics, tracing, crash and error reporting |

## Key technical decisions

1. **Keep the exercise engine separate from AI providers.** Use ports and adapters: `LlmProvider`, `SpeechToTextProvider`, `PronunciationAssessor`, `TextToSpeechProvider`. Business logic depends only on these interfaces, so a vendor can be swapped without changing it.
2. **Generic exercise engine.** The client renders by `engineType`; the backend scores through a scorer registry keyed by `engineType` (see 06).
3. **Exam profiles are data, not code.** Section order, timing, rules and scale mappings live in configuration (CMS-09).
4. **Asynchronous AI scoring.** The client uploads the recording or text, receives an attempt ID, and then gets the result by push or polling. Results usually arrive in seconds.
5. **Versioned prompts and rubrics.** Prompts and rubrics live in the repository or CMS with versions. Every result stores the versions used.
6. **Structured AI outputs.** Use JSON schemas, validate every response, retry with limits, and fall back gracefully.
7. **Cost control.** Track AI cost per request, per user and per plan, and enforce plan limits (ACC-03). Cache where it is safe, for example text-to-speech for static content.
8. **Offline packs.** Objective items (and their audio) can be downloaded. Attempts are stored locally and synced later.
9. **Shared domain logic.** Validation, timers and objective scoring live in the KMP shared module, so they behave the same offline and online.

## Backend modules (bounded contexts)

| Module | Responsibilities |
| --- | --- |
| Auth | Sign up and in, tokens, social login, sessions |
| Users & profile | Profile, goals, native language, target exams, preferences, consents |
| Content | Items, assets, task types, exam tags, exam profiles, versions, publishing |
| Attempts | Starting, saving, resuming and submitting attempts and responses |
| Scoring | Objective scorers, AI scoring jobs, calibration, feedback generation |
| Progress | Skill estimates, current CEFR level and level history, evolution by task type, exam estimates, history, statistics |
| Reports | Generate progress PDFs from templates (charts included), store them briefly, return a signed download URL |
| Recommendations | "Recommended for you", study plan generation |
| Mock tests | Mock sessions, sections, adaptive routing, reports |
| Tutor | Conversations, scenarios, tutor-generated exercises |
| Billing | Plans, entitlements, store receipts, usage limits |
| Notifications | Push, email, reminders |
| Admin | CMS APIs, roles, review workflow, item statistics |

## Data model (core entities)

```mermaid
erDiagram
  USER ||--|| PROFILE : has
  USER ||--o{ TARGET_EXAM : sets
  USER ||--o{ ATTEMPT : makes
  USER ||--o{ SKILL_ESTIMATE : has
  USER ||--o{ TUTOR_SESSION : has
  USER ||--o| SUBSCRIPTION : has
  USER ||--o{ LEVEL_SNAPSHOT : has
  USER ||--o{ TASK_TYPE_PROGRESS : has
  USER ||--o{ REPORT_EXPORT : generates
  TASK_TYPE ||--o{ TASK_TYPE_PROGRESS : tracks
  EXAM ||--o{ EXAM_TASK_MAP : maps
  TASK_TYPE ||--o{ EXAM_TASK_MAP : maps
  TASK_TYPE ||--o{ ITEM : classifies
  ITEM ||--o{ ITEM_VERSION : versions
  ITEM_VERSION ||--o{ ASSET : uses
  ATTEMPT }o--|| ITEM_VERSION : answers
  ATTEMPT ||--o| SCORE : produces
  SCORE ||--o| FEEDBACK : explains
  MOCK_SESSION ||--o{ ATTEMPT : groups
  EXAM ||--o{ EXAM_PROFILE : configures
  MOCK_SESSION }o--|| EXAM_PROFILE : follows
```

| Entity | Key fields |
| --- | --- |
| User | id, email, authProviders, createdAt, deletedAt |
| Profile | userId, displayName, nativeLanguage, goals[], selfReportedLevel, targetLanguage (default `en`), timezone, dailyMinutes |
| TargetExam | userId, examCode, targetScore, examDate, isPrimary |
| Exam | code, name, owner, scaleType, scaleMin, scaleMax, scaleStep |
| ExamProfile | examCode, formatVersion, sections (JSON), rules (JSON), scaleMapping (JSON) |
| TaskType | id, skill, defaultEngineType, description |
| ExamTaskMap | examCode, taskTypeId, weight (importance for recommendations), nativeName (for example "Repeat Sentence") |
| Item | id, taskTypeId, currentVersion, status |
| ItemVersion | itemId, version, engineType, cefrLevel, difficulty, examTags[], payload (JSON), answerKey, scoring, explanation, reviewedBy |
| Asset | id, type (audio/image/text), uri, accent, durationSec, transcript |
| Attempt | id, userId, itemVersionId, mode, startedAt, submittedAt, response (JSON or recording URI), mockSessionId |
| Score | attemptId, internal, cefr, criteria (JSON), examEstimate (JSON), rubricVersion, promptVersion, provider |
| Feedback | attemptId, topIssues (JSON), strengths, modelAnswer |
| SkillEstimate | userId, skill, internal, cefr, confidence, updatedAt |
| LevelSnapshot | userId, overallCefr, overallStatus, perSkill (JSON: for each of listening, speaking, reading, writing, grammar, vocabulary → cefr, status, confidence, evidenceCount), changedAt (one row per level change) |
| TaskTypeProgress | userId, taskTypeId, attempts, avgScore, bestScore, avgTimeSec, trend, lastPracticedAt, recurringIssues (JSON); updated after each attempt |
| ReportExport | id, userId, periodStart, periodEnd, sections[], includeName, includeTargetExam, status, fileUri, createdAt, expiresAt |
| MockSession | id, userId, examProfileId, status, sectionState (JSON), report (JSON) |
| TutorSession | id, userId, scenario, transcript, summary |
| Subscription | userId, plan, store, status, renewsAt |
| UsageCounter | userId, metric (for example `ai_corrections`), period, count |
| Consent | userId, type (recordings, data training, marketing), granted, at |

## API sketch (REST, versioned under `/v1`)

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/auth/signup`, `/auth/login`, `/auth/oauth/{provider}` | Authentication |
| GET/PATCH | `/me/profile` | Profile, goals, native language |
| GET/PUT | `/me/target-exams` | Manage target exams |
| GET | `/home` | Recommendations, continue list, countdown |
| GET | `/items?skill=&taskType=&exam=&cefr=&duration=&mode=` | Browse and filter exercises |
| GET | `/items/{id}` | Item for the player (no answer key) |
| POST | `/attempts` | Start an attempt |
| POST | `/attempts/{id}/recording` | Get a signed upload URL for audio |
| POST | `/attempts/{id}/submit` | Submit a response |
| GET | `/attempts/{id}/result` | Score and feedback (may return `processing`) |
| GET | `/me/progress` | Dashboard data |
| GET | `/me/level`, `/me/level/history` | Current English level and level history |
| GET | `/me/progress/task-types`, `/me/progress/task-types/{id}` | Evolution by test type |
| POST | `/me/reports` | Request a progress PDF (period, sections, options); returns a report ID |
| GET | `/me/reports/{id}` | Status and signed download URL |
| POST | `/mock-sessions`, `/mock-sessions/{id}/next` | Run mock tests |
| POST | `/tutor/sessions`, `/tutor/sessions/{id}/messages` | Tutor conversation |
| GET | `/me/recordings`; DELETE `/me/recordings/{id}`; DELETE `/me` | Privacy controls |
| * | `/admin/*` | CMS operations (role-protected) |

## Security essentials

- TLS everywhere; encryption at rest for the database and object storage.
- Answer keys are never sent to the client for exam-mode items before submission.
- Recordings are stored with private access and served only through short-lived signed URLs.
- Role-based access control for the admin and reviewer roles.
- Rate limiting on AI endpoints.

## Testing strategy

- Unit tests for every objective scorer and engine type.
- A **golden dataset** of speaking and writing responses scored by human raters. It is used as a regression suite whenever a prompt, model or provider changes.
- Contract tests for AI adapters, with recorded fixtures.
- End-to-end tests for the main flows (F1–F6 in 04).
