# 01 — Product overview

## Name and brand

| Item | Decision |
| --- | --- |
| Name | **Examelon** (*exam* + *chameleon*). Like a chameleon, the app adapts to whichever exam the user is preparing for. |
| App store name | "Examelon: English Exam Prep" (suggestion) |
| Tagline | "One app that adapts to every English exam." |
| Mascot | A chameleon. It can change color to signal the active target exam or skill. The final visual identity is not defined yet. |
| Voice and tone | A confident, encouraging, precise coach who knows the exams. Plain English in the UI (about B1–B2 readability). Users are adults with a high-stakes goal, so avoid a childish tone. |
| Trademark status | No conflicting app or brand was found in web, app store and US trademark searches (Nov 2026). Formal clearance (INPI, USPTO, EUIPO; Nice classes 9 and 41) and domain registration are still pending. |

## Problem

Each English proficiency exam has its own format, timing and scoring criteria. People who already speak English well still lose points for three reasons:

- they do not know the task types,
- they manage time badly,
- they do not know what the graders value.

Prep material is expensive and scattered. Very little of it gives real feedback on speaking and writing.

## Solution

A single practice platform with:

1. **A bank of practice tests organized by skill:** Listening, Speaking, Reading, Writing, Grammar & Vocabulary.
2. **Exam tags on every exercise.** Each one shows the exams where that task type appears.
3. **Optional target exams.** When the user sets one, Examelon recommends what to practice and estimates a score on that exam's scale.
4. **Optional mock tests.** Full or sectional tests that follow an exam's real structure and rules.
5. **AI feedback** on speaking and writing that explains what is wrong, why, and how to improve.
6. **An AI tutor** for conversation practice, role-plays and explanations.
7. **Progress analytics:** how each skill and each test type evolves, the user's current English level (CEFR), recurring weak points and recommendations. Everything can be shared as a PDF report.

## Target users

Primary audience: adults who already speak English (about CEFR B1 and above) and need an official score.

| Segment | Goal | Typical exams |
| --- | --- | --- |
| Study abroad | University admission | TOEFL iBT, IELTS Academic, DET, PTE Academic, Cambridge C1/C2 |
| Immigration | Visa or residence | IELTS General Training, PTE Academic |
| Career | Job requirement, promotion | TOEIC, Cambridge, IELTS |
| Job screening | Customer-service and call-center hiring | SVAR |
| Self-assessment | Know and improve their level | None yet (CEFR estimate) |

### Personas

- **Ana, 24, software developer.** Applying for a master's abroad. Needs a TOEFL score in four months. Strong at reading, insecure about speaking under time pressure.
- **Rafael, 31, nurse.** Preparing for IELTS General Training for immigration. Works shifts and studies in short sessions on his phone.
- **Priya, 22, recent graduate.** Applying to customer-support jobs. Employers screen candidates with SVAR. She needs pronunciation and fluency practice.
- **Lucas, 28, product manager.** No exam date yet. Wants to know his real level and improve his speaking and writing at work.

### Not the target

Absolute beginners, children, and people learning English from zero.

## Product principles

1. **Skill-first, exam-aware.** Navigation is by skill. Exams shape recommendations, tags and mock tests.
2. **User autonomy.** Recommend; never force a path.
3. **Feedback over scores.** Always explain what is wrong, why, and how to improve.
4. **Honest scoring.** Show estimates as ranges, and never imply they equal official scores.
5. **Exam fidelity where it matters.** In exam mode, follow the exam's real timing, replay rules and task formats.
6. **Short sessions.** Most exercises take 2–15 minutes. Full mock tests are available for longer sessions.
7. **Modular and extensible.** A new exercise type or exam should be configuration plus content, not a rewrite.

## Practice mode vs exam mode

| | Practice mode | Exam mode |
| --- | --- | --- |
| Purpose | Learn and improve | Rehearse real conditions |
| Timer | Optional or relaxed | Real exam timing |
| Audio | Adjustable speed, unlimited replays | Exam replay rules (for example, play once) |
| Help | Hints, tap-to-define, transcripts after answering | None during the test |
| Spellcheck | Allowed | Off, as in the real exam |
| Feedback | Right after each item | After the section or test |

## Scope

**In scope over time:** the seven exams, six skill areas, mock tests, AI feedback, the AI tutor, progress analytics, study plans, subscriptions, and later a plan for schools and teachers.

**Out of scope:** teaching English from zero, registering or booking official tests, issuing certificates, a marketplace of human tutors (maybe later), and languages other than English.

## Business model (initial hypothesis)

- **Freemium.** Free: the diagnostic and limited daily practice. Premium: unlimited AI feedback, mock tests, the AI tutor and advanced analytics.
- **AI usage limits per plan** to control cost.
- **Payments:** Google Play Billing, App Store in-app purchase, and card payments on the web.
- Prices and the exact free tier are open questions. See [10-glossary-and-open-questions.md](10-glossary-and-open-questions.md).

## Competitive context

There are many single-exam apps (IELTS-only or TOEFL-only) and many AI feedback tools. Examelon's angle is one skill-based bank that covers all major exams, recommendations that know the target exam, and feedback that teaches instead of only grading.
