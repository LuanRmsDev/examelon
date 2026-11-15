# 10 — Glossary and open questions

## Glossary

| Term | Meaning in Examelon |
| --- | --- |
| **Band** | A score level on IELTS (0–9) or the new TOEFL (1–6) scale |
| **BPO** | Business process outsourcing (for example, call centers); a common SVAR use case |
| **Calibration** | Adjusting AI scores and scale mappings using human-rated and official results |
| **CEFR** | Common European Framework of Reference for Languages (A1–C2). Examelon's internal common scale. Not an exam. |
| **CMS** | The admin area where content is created, reviewed and published |
| **DET** | Duolingo English Test |
| **Current level** | The user's estimated CEFR level, overall and for each skill, shown on the Progress tab with a status: Not assessed, Provisional, Established or Needs update |
| **Established level** | A skill level backed by the minimum evidence defined in 05 |
| **Diagnostic** | The optional initial adaptive test that estimates the level per skill |
| **Engine type** | How an item is rendered and scored (for example `multiple_choice`, `audio_recording`) |
| **Exam mode** | Practice under a real exam's timing and rules, with no help |
| **Exam profile** | Configuration of an exam's mock test: sections, timing, rules, scale |
| **Exam tag** | A label on an item listing the exams where its task type appears |
| **Golden set** | Responses scored by qualified human raters, used to calibrate and regression-test AI scoring |
| **IPA** | International Phonetic Alphabet |
| **IRT** | Item response theory; a statistical model for item difficulty and user ability |
| **Item** | A single exercise or question in the bank |
| **L1** | The user's native language |
| **LLM** | Large language model |
| **Mock test** | A simulated exam, either one section or the full test |
| **Practice mode** | Practice with help: hints, transcripts, explanations, adjustable speed |
| **Progress report** | The shareable PDF summary of level and evolution (PRG-10) |
| **PTE** | Pearson Test of English (Academic) |
| **STT** | Speech-to-text (automatic speech recognition) |
| **SVAR** | Spoken English Voice and Accent Recognition test by SHL, used in hiring |
| **Target exam** | An exam the user is preparing for; optional, and there can be several |
| **Task type** | The pedagogical and exam classification of an item (for example `listen_repeat`) |
| **TTS** | Text-to-speech |

## Open questions

| # | Question | Notes / current leaning |
| --- | --- | --- |
| 1 | Launch market: global from day one, or a few countries first? | The app is English-only, so this mostly affects marketing, pricing, payments and data rules (LGPD, GDPR) |
| 2 | Pricing and free-tier limits | Freemium; AI usage limits per plan |
| 3 | When to start charging | The roadmap puts it in Phase 4; it could move earlier |
| 4 | AI vendors for LLM, STT, pronunciation assessment and TTS | Choose on quality, latency, cost per correction and data-processing terms; keep them behind adapters |
| 5 | Content production model | In-house teachers, AI drafting with human review, or a partnership with a language school |
| 6 | Allow users under 18? | If yes: guardian consent and stricter privacy |
| 7 | Web version in the MVP or later? | Writing practice benefits from desktop |
| 8 | Which task types go first? | Those shared by the most exams (see 02) |
| 9 | Cambridge B2 First and C2 Proficiency formats | Not confirmed yet; verify before Phase 3 |
| 10 | Include TOEIC Speaking & Writing, Versant or other tests? | Not in scope yet |
| 11 | Brand identity (colors, logo, mascot design) | Chameleon mascot agreed; visual identity not defined |
| 12 | Trademark and domain for "Examelon" | Web and US trademark searches found no conflict; still need INPI/USPTO/EUIPO clearance and the .com/.app domains |
| 13 | Official scale concordances (CEFR ↔ each exam) | Collect official tables before showing exam-scale estimates |

## Resolved decisions

| Date | Decision |
| --- | --- |
| 2026-11-15 | Name: **Examelon**. |
| 2026-11-15 | The app is skill-first; the target exam is optional and only drives recommendations. |
| 2026-11-15 | The app is English-only, for people who already speak English. |
| 2026-11-15 | The progress PDF has **no** verification QR code or link. |
| 2026-11-15 | The user sees a level for each skill (Listening, Speaking, Reading, Writing, Grammar, Vocabulary) and an overall level. Minimum evidence to leave "Provisional" follows market placement tests (see 05). The overall level is the average of the four core skills. |
