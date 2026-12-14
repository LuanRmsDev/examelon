# Examelon — Product Context Pack

> **One app that adapts to every English exam.**

This folder describes **Examelon**, a mobile and web app for people who already speak English and need to prepare for an English proficiency exam. It is written for AI assistants (and humans) who will design, build, test or write content for the product.

**Read this file first.** Then open the other files as your task requires.

Status: product definition; the first feature (listen & repeat) and the admin dashboard are built. How to run, build an environment for and operate what exists: [engineering guides](engineering/local-development.md). Last updated: 2026-11-28.

---

## Examelon in 60 seconds

- **What:** an English exam-preparation platform. It has practice tests for Listening, Speaking, Reading, Writing, and Grammar & Vocabulary, plus optional mock exams, AI feedback and an AI tutor.
- **Who:** people who already speak English (about CEFR B1 and above). They are preparing for TOEFL iBT, IELTS, Cambridge English (B2 First, C1 Advanced, C2 Proficiency), TOEIC, Duolingo English Test (DET), PTE Academic or SVAR.
- **How:** the app is organized **by skill, not by exam**. Users can set a target exam if they want. Examelon then recommends the skills and task types that matter most for that exam. Users can always pick any exercise freely.
- **Language:** the whole app is in English: interface, content and feedback. It teaches **the exam**, not the language from scratch.
- **Progress:** users follow their evolution in each test type, see their current English level (CEFR) in each skill and overall, and can share everything as a PDF report.
- **Differentiator:** one shared bank of exercises. Each exercise is tagged with the exams where that task type appears. A generic exercise engine runs them all, and AI gives detailed feedback on speaking and writing.

## Non-negotiable product decisions

When a task conflicts with one of these, follow these rules and point out the conflict.

1. **Skill-first navigation.** Never split the app into separate per-exam apps or sections. Exams act as tags, filters, recommendations and optional mock-test profiles.
2. **The target exam is optional and can be changed at any time.** Free choice of any exercise is always available.
3. **English-only app at launch.** The code must still keep strings external (i18n-ready) so other languages can be added later.
4. **AI scores are estimates.** Never claim an Examelon score equals an official score. Show ranges and say how uncertain they are.
5. **Each exam has its own format and scoring criteria.** Do not reuse one evaluation model for every exam.
6. **All content is original or properly licensed.** Exam names are trademarks of their owners. Use them only to describe what the app prepares for, together with a non-affiliation notice.
7. **AI providers (LLM, speech-to-text, text-to-speech) sit behind interfaces.** That way a provider can be swapped without changing business logic.
8. **Voice recordings are personal data.** They need explicit consent, and the user must be able to delete them.

## File index

| File | What it covers |
| --- | --- |
| [01-product-overview.md](01-product-overview.md) | Vision, audience, brand, principles, scope, business model |
| [02-exams-reference.md](02-exams-reference.md) | Supported exams: formats, score scales, task types, shared task map, sources. One folder per exam, with its own README and content: [`../exams/`](../exams/README.md) |
| [03-functional-requirements.md](03-functional-requirements.md) | All functional requirements by module, with IDs and priorities |
| [04-user-experience.md](04-user-experience.md) | Navigation, screens, key user flows, UX rules |
| [05-scoring-and-feedback.md](05-scoring-and-feedback.md) | Scoring system, criteria, CEFR, score estimates, disclaimers |
| [06-exercise-engine-and-content.md](06-exercise-engine-and-content.md) | Exercise types, task taxonomy, item schema, exam profiles, CMS, content rules |
| [07-architecture.md](07-architecture.md) | Tech stack, components, data model, AI integration, API |
| [08-non-functional-requirements.md](08-non-functional-requirements.md) | Performance, privacy, security, accessibility and more |
| [09-roadmap.md](09-roadmap.md) | Phases from MVP to growth |
| [10-glossary-and-open-questions.md](10-glossary-and-open-questions.md) | Terms, abbreviations and decisions still open |

## Outside this folder

| Where | What |
| --- | --- |
| [engineering/](engineering/local-development.md) | Engineering guides: [local development](engineering/local-development.md), [environment setup](engineering/environment-setup.md), [operations](engineering/operations.md), [new feature checklist](engineering/new-feature-checklist.md) |
| [legal/](legal/README.md) | Legal and compliance: laws, Google Play and App Store policies, data inventory, request and breach runbooks. The public pages (privacy, terms, ...) live in `composeApp/src/wasmJsMain/resources/legal/` |
| [../design-system/](../design-system/CLAUDE.md) | The design source the UI is built from: tokens, components, screens, logos, icons |
| [../deploy/](../deploy) | The production server's Dockerfile, Compose file and Caddyfile (CI reads them, so they stay next to the code) |

## Conventions used in these docs

- **Requirement IDs** use a module prefix: `ONB` onboarding, `NAV` navigation, `LIS` listening, `SPK` speaking, `RDG` reading, `WRT` writing, `GRV` grammar & vocabulary, `SIM` exam simulation, `PRG` progress, `TUT` AI tutor, `PLN` study plan, `ENG` engagement, `ACC` accounts & payments, `CMS` admin, `NFR` non-functional.
- **Priorities:** `P1` = Phase 1 (MVP), `P2` = Phase 2, `P3` = Phase 3, `P4` = Phase 4. See [09-roadmap.md](09-roadmap.md).
- **MUST / SHOULD / MAY** have their usual meaning in requirements (RFC 2119).
- **Exam facts were checked in November 2026.** Exam formats change: TOEFL changed in January 2026. Check them again before building exam-specific content.
- Code, identifiers, UI copy and content are in **English**.
