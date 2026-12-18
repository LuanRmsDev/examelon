# 03 — Functional requirements

The product is split into **modules** so it is easy to build and so new exercise types can be added without redesigning the app. Each requirement has an ID and a priority (`P1` = MVP … `P4` = Growth). See [09-roadmap.md](09-roadmap.md).

## Module map

| Module | Prefix | Purpose |
| --- | --- | --- |
| User profile & onboarding | `ONB` | Account, goals, level, optional target exam |
| Navigation & recommendations | `NAV` | Skill-first home, free choice, exam-aware suggestions |
| Listening | `LIS` | Listening comprehension practice |
| Speaking | `SPK` | Recorded speaking practice with AI evaluation |
| Reading | `RDG` | Reading comprehension practice |
| Writing | `WRT` | Writing practice with AI correction |
| Grammar & Vocabulary | `GRV` | Language accuracy and range |
| Exam simulation | `SIM` | Mock tests that follow each exam's structure |
| Progress & analytics | `PRG` | Dashboards, evolution by test type, current English level, history, PDF sharing |
| AI tutor | `TUT` | Conversation, role-play, explanations |
| Study plan | `PLN` | Personalized schedule |
| Engagement | `ENG` | Streaks, challenges, leaderboard |
| Accounts & payments | `ACC` | Plans, billing, data rights |
| Content management (admin) | `CMS` | Authoring, review, publishing, calibration |

---

## ONB — User profile & onboarding

| ID | Requirement | Priority |
| --- | --- | --- |
| ONB-01 | Sign up and sign in with email and password, Google or Apple (OAuth2). | P1 |
| ONB-02 | Ask for the user's native language (L1). It is used to tailor pronunciation and grammar feedback to typical L1 interference, and for analytics. It does **not** change the UI language. | P1 |
| ONB-03 | Ask for the user's goal: general improvement, exam preparation, professional English, academic studies, or job screening. Multiple choices allowed. | P1 |
| ONB-04 | A target exam, chosen from the exams the app has content for, or "none". Target score and exam date are not asked. | P1 |
| ONB-05 | ~~Self-reported current level (A1–C2).~~ Not asked: the placement test (ONB-06, ONB-11) gives the level. | P1 |
| ONB-06 | Optional adaptive diagnostic test covering all skills (about 15–20 min). It returns a provisional CEFR level per skill and, if a target exam is set, an estimated score range. The user can skip it and take it later. | P1 |
| ONB-07 | Target proficiency, as a CEFR level or an exam score. | P1 |
| ONB-08 | Microphone permission and test, with a clear explanation of why recordings are needed and how they are stored. | P1 |
| ONB-09 | Activity and performance history in the profile. | P1 |
| ONB-10 | Daily time available and preferred practice time (used by the study plan and reminders). | P2 |
| ONB-11 | The placement test is offered on Home until it has been taken once, then only from Profile. A free learner can take it once; a premium learner any number of times. | P4 |
| ONB-13 | The placement test has at most 50 questions: grammar, vocabulary, reading, more listening (dictation) and speaking questions (listen to a sentence and say it back, easier to harder), so a test measures six skills: grammar, vocabulary, reading, listening, **fluency** and **pronunciation**. The speaking questions give no single speaking level: pronunciation is how clearly the words came out (by what the speech recognizer understood) and fluency is how smoothly it was said (pace against the recording, pauses, how much of the sentence was said), both estimates. **Half of the listening and half of the speaking questions are in a generated (text-to-speech) voice and half in a real person's**, because learners hear generated voices every day; a clip says which it is, and a test with only one kind uses what it has. Every question has its own time, shown as a countdown. **Next stays disabled until the question is answered** (a speaking question: until the recording is kept); when the time runs out the test moves on whether or not it was answered, and the learner cannot go back. Speaking is left out when the server cannot listen, and fluency and pronunciation are not measured when nothing was recorded. The result shows a level for each of the skills. | P4 |
| ONB-14 | After a placement test the learner can open it again and see every question: what was asked, what they answered, the right answer, the explanation and whether it was right; for speaking, the sentence, what was heard, word-by-word marks, the pronunciation and fluency scores and what to improve. The review is kept for the learner (never the recordings) until they delete the account, and is reachable from the result and from Progress. | P4 |
| ONB-12 | Right after the first sign-up the app asks six short questions before showing anything else, including the placement test: name (optional), year of birth (required; under 13 is refused), native language, country (optional), goals (up to three), target exam (or none) and daily practice time. The level is not asked: the placement test finds it (ONB-05, ONB-06). Afterwards each answer can be changed on its own by tapping it in Profile → Your details; the name and the year of birth cannot be changed (the server keeps what was first given). The server accepts only the fixed lists. Gender and nationality are not collected on purpose. | P1 |

**Decision:** the app does not ask which language the user wants to study, because English is the only target language. The data model keeps a `target_language` field that defaults to `en` so other languages can be added later.

## NAV — Navigation & recommendations

| ID | Requirement | Priority |
| --- | --- | --- |
| NAV-01 | The home screen is organized by skill: Listening, Speaking, Reading, Writing, Grammar & Vocabulary, plus entries for Mock tests and AI Tutor. It is never organized by exam. | P1 |
| NAV-02 | A "Recommended for you" block. With a target exam, it is based on that exam's task types and the user's weak points. Without one, it is based on weak points only. | P1 |
| NAV-03 | Free choice is always available. The user can browse any exercise and filter by skill, task type, exam, CEFR level, duration and mode (practice or exam). | P1 |
| NAV-04 | Every exercise shows its exam tags, for example "Appears in: TOEFL · PTE · SVAR". | P1 |
| NAV-07 | **Practice by task type.** After choosing a skill, the learner chooses a task type (for example "Dictation", "Opinion essay", "Choose the response"), each with its name, a one-line description, how many sets or tests it has and the exams it prepares for; then that type's sets. Practice is never split by exam. The target exam's task types come first and its tag leads the "Prepares for" line. Names and descriptions live in `shared/.../exercise/TaskTypes.kt` (a test fails when content uses a type without one); mock-only types stay out. | P1 |
| NAV-05 | The user can change or remove the target exam at any time, and recommendations update immediately. | P1 |
| NAV-06 | A "Continue where you left off" entry for unfinished exercises and mock tests. | P1 |
| NAV-07 | Search across exercises and topics. | P2 |

## LIS — Listening

| ID | Requirement | Priority |
| --- | --- | --- |
| LIS-01 | Audio in different accents: US, UK, Australian, Canadian and Indian English. | P1 |
| LIS-02 | Adjustable audio speed in practice mode only. | P1 |
| LIS-03 | Question types: multiple choice (single and multiple answer), true/false, complete the sentence, fill in the blanks, identify specific information, choose the best response to a spoken prompt, match a photo to a statement, and dictation (type what you hear). | P1 |
| LIS-04 | Audio content types: short utterances, dialogues and conversations, announcements, lectures and academic talks, workplace conversations. | P1 |
| LIS-05 | After answering, show the transcript and highlight the segment that contains the answer. | P1 |
| LIS-06 | An explanation for each answer. | P1 |
| LIS-07 | In exam mode, limit replays according to the exam's rule (once for TOEIC, twice for Cambridge). | P1 |
| LIS-08 | Summarize a spoken text in writing, corrected by AI. | P2 |
| LIS-09 | A note-taking pad, switched on or off according to the exam's rule. | P2 |

## SPK — Speaking

**This is one of the most important modules.** The differentiator: the user answers freely and gets a detailed evaluation, not just a transcription.

| ID | Requirement | Priority |
| --- | --- | --- |
| SPK-01 | Record answers with the microphone, with preparation and response timers per task. | P1 |
| SPK-02 | Core task types: read aloud, listen and repeat, answer a short question, open questions, describe an image, respond to an everyday situation, talk freely about a topic. | P1 |
| SPK-03 | More task types: retell a lecture, interview simulation, discuss abstract topics, summarize a group discussion, choose the correct spoken sentence, identify the error in a spoken sentence (SVAR style). | P2 |
| SPK-04 | Automatic speech recognition (speech-to-text) of every answer. | P1 |
| SPK-05 | Fluency analysis: speaking rate, pauses, hesitations, self-corrections. | P1 |
| SPK-06 | Pronunciation analysis at word level, with model audio to compare. | P1 |
| SPK-07 | Advanced pronunciation analysis at phoneme level, including stress and intonation, and focused on typical problems for the user's native language. | P2 |
| SPK-08 | Vocabulary and grammar analysis of the transcript. | P1 |
| SPK-09 | Feedback on clarity, coherence and how well the answer fits the task. | P1 |
| SPK-10 | Improvement suggestions and an improved model answer. | P1 |
| SPK-11 | A score for each criterion on the CEFR-based internal scale. | P1 |
| SPK-12 | Scores on the target exam's rubric and scale, shown as ranges. | P3 |
| SPK-13 | An AI examiner by voice that asks follow-up questions adapted to the answers (IELTS Speaking, TOEFL Take an Interview). | P2 |
| SPK-14 | An AI partner candidate for paired tasks (Cambridge Speaking). | P3 |
| SPK-15 | A history of recordings, so the user can hear their own progress. | P1 |
| SPK-16 | Detect memorized or template-like answers and warn the user. | P2 |

## RDG — Reading

| ID | Requirement | Priority |
| --- | --- | --- |
| RDG-01 | Question types: multiple choice (single and multiple), true/false/not given, matching headings, matching information, fill in the blanks (typed, dropdown, drag and drop), sentence completion, complete the words (missing letters), reorder paragraphs, highlight the answer, insert a sentence. | P1 |
| RDG-02 | Skills practiced: main idea, specific detail, inference, vocabulary from context. | P1 |
| RDG-03 | Texts from daily life, academic settings and the workplace, at different difficulty levels and tagged by CEFR level and exam. | P1 |
| RDG-04 | A timer and time control; real timing in exam mode. | P1 |
| RDG-05 | An explanation for each answer that points to the evidence in the text. | P1 |
| RDG-06 | A highlighter. | P2 |
| RDG-07 | Tap a word to see its English definition (practice mode only). | P2 |

## WRT — Writing

| ID | Requirement | Priority |
| --- | --- | --- |
| WRT-01 | An editor with a word counter and timer. Spellcheck and autocorrect are off in exam mode. | P1 |
| WRT-02 | Task types: free writing, short answers, build a sentence, argumentative essay, academic discussion post, describe a graph/table/process, describe a photo, email and letter, summary of a text or audio, academic writing. | P1 |
| WRT-03 | Minimum and maximum word counts and a time limit for each task. | P1 |
| WRT-04 | AI correction covering grammar, vocabulary, coherence and cohesion, text structure, and how well the task was achieved. | P1 |
| WRT-05 | Inline corrections showing the error, a suggestion and a short explanation. | P1 |
| WRT-06 | The original answer side by side with a revised version, plus a model answer one level above the user's. | P1 |
| WRT-07 | Rewrite and resubmit, then compare the scores. | P2 |
| WRT-08 | Scores on the target exam's rubric when one is set (for example, IELTS's four writing criteria). | P3 |

## GRV — Grammar & Vocabulary

| ID | Requirement | Priority |
| --- | --- | --- |
| GRV-01 | Item types: multiple choice, complete the sentence, identify the mistake, sentence transformation (key word), word formation, choose the correct sentence, build a sentence (word ordering). | P1 |
| GRV-02 | Topics: prepositions, verb tenses, conditionals, passive voice, reported speech, inversion, articles, phrasal verbs, collocations, synonyms and antonyms, vocabulary in context, academic vocabulary, workplace vocabulary. | P1 |
| GRV-03 | A short explanation in English for every rule, with examples. | P1 |
| GRV-04 | Personalized items generated from the user's own mistakes in writing and speaking. | P2 |
| GRV-05 | Flashcards with spaced repetition. The user can save any word from a text or audio. | P2 |
| GRV-06 | Audio pronunciation and an IPA transcription for each word. | P2 |

## SIM — Exam simulation

The user picks an exam and takes a mock test. **Each exam has its own format and criteria. Never use one evaluation model for all exams.**

| ID | Requirement | Priority |
| --- | --- | --- |
| SIM-01 | Mock tests by skill or section (for example, "IELTS Listening" only). | P2 |
| SIM-02 | Full mock tests. | P2 (generic), P3 (exam-specific) |
| SIM-03 | Exam-specific structure: section order, timing, item types and rules (replay limits, adaptive stages, no pause where the real exam has none). | P3 |
| SIM-04 | An adaptive engine that can be configured per exam: linear, multistage (TOEFL Reading and Listening) or adaptive item by item. | P3 |
| SIM-05 | An instructions screen before each section. | P2 |
| SIM-06 | Rules specific to each question type. | P3 |
| SIM-07 | A layout that resembles the exam's (timer, navigation, screen structure) without using logos or official content. | P3 |
| SIM-08 | Scoring on the exam's criteria and scale, with the CEFR equivalent, shown as ranges. | P3 |
| SIM-09 | A consolidated result: score per section and per task type, time per item, strengths and weaknesses. | P2 |
| SIM-10 | Mock test history and comparison over time. | P3 |
| SIM-11 | Resume an interrupted mock test, with a note when the real exam would not allow it. | P2 |

Exams supported over time: IELTS (Academic and General Training), TOEFL iBT, Cambridge (B2 First, C1 Advanced, C2 Proficiency), TOEIC L&R, PTE Academic, SVAR. CEFR is used as a common level scale, not as an exam.

## PRG — Progress & analytics

The user needs to see whether they are really improving.

| ID | Requirement | Priority |
| --- | --- | --- |
| PRG-01 | A dashboard with performance per skill, the estimated CEFR level, and current level vs target. | P1 |
| PRG-02 | How each skill evolves over time. | P1 |
| PRG-03 | Exercise history. | P1 |
| PRG-04 | Average score, accuracy rate and average response time. | P1 |
| PRG-05 | Recommendations based on performance; these feed NAV-02. | P1 |
| PRG-06 | Recurring difficulties by task type, grammar topic or pronunciation issue. | P2 |
| PRG-07 | Estimated CEFR level (A1–C2) calibrated with enough data. | P2 |
| PRG-08 | Estimated score range on the target exam's scale, a readiness indicator, and a countdown to the exam date. | P3 |
| PRG-09 | Mock test history and comparison of results over time. | P3 |
| PRG-10 | **Share progress as PDF.** The user generates a PDF report of their progress and shares it through the device's share sheet (email, messaging apps, LinkedIn, files) or saves it. The user chooses the period and the sections to include. Contents and rules: [04-user-experience.md](04-user-experience.md#progress-pdf-report). | P1 |
| PRG-11 | **Evolution by test type.** For every task type the user has practiced (for example "Listen and Repeat" or "Write an Essay"), show over time: score or accuracy trend, number of attempts, average and best score, average time, date last practiced, and recurring mistakes. When a target exam is set, also show the exam's own name for that task (for example PTE "Repeat Sentence"), and list the exam's task types the user has not practiced yet. | P1 |
| PRG-12 | **Current English level in each skill.** Show the current CEFR level (A1–C2) for each skill — Listening, Speaking, Reading, Writing, Grammar and Vocabulary — and an overall level. Each level shows its status (Not assessed, Provisional, Established, Needs update), progress toward the next level, a confidence indicator, the date of the last update and, while provisional, how many more exercises are needed to confirm it. The minimum evidence follows market placement tests. Rules: [05-scoring-and-feedback.md](05-scoring-and-feedback.md#current-level-classification). | P1 |
| PRG-13 | **Level history.** A timeline of level changes, overall and per skill, with the date of each change. | P1 |
| PRG-14 | **Test results and a progress graph.** The results of the tests a learner took (placement now, mock tests later) with the level in each skill, and a graph of how the overall and per-skill level changed, reachable from Profile. Practice scores are not kept. A test keeps a review of its questions (ONB-14). | P4 |

## TUT — AI tutor

**This module can be one of the app's main differentiators.** The tutor explains not only what is wrong, but why it is wrong and how to improve.

| ID | Requirement | Priority |
| --- | --- | --- |
| TUT-01 | Conversation with AI by text and by voice. | P2 |
| TUT-02 | Role-plays of real situations: job interview, daily stand-up meeting, business presentation, casual conversation, academic discussion, travel, customer-service call (SVAR prep), exam speaking practice. | P2 |
| TUT-03 | Explanations of grammar errors: what, why, and how to improve. | P2 |
| TUT-04 | Suggestions of more natural expressions. | P2 |
| TUT-05 | Pronunciation correction during the conversation. | P2 |
| TUT-06 | Vocabulary explanations. | P2 |
| TUT-07 | Personalized exercises generated on request and saved to the user's practice list. | P2 |
| TUT-08 | Feedback that uses the user's history, level and target exam. | P2 |
| TUT-09 | Difficulty adapted to the user's level. | P2 |
| TUT-10 | An "Ask the tutor" button on every result screen (for example, "Why is B wrong?"). | P2 |

**Guardrails:** the tutor stays on English and exam topics. It never claims to give official scores. It never reveals answers during an exam-mode test. It never helps with cheating on a real exam.

## PLN — Study plan

| ID | Requirement | Priority |
| --- | --- | --- |
| PLN-01 | A personalized plan built from the target exam, date, available time and weakest skills. | P2 |
| PLN-02 | The plan adjusts automatically when the user skips days or improves. | P2 |
| PLN-03 | The plan is only a suggestion; the user can ignore it and practice anything. | P2 |
| PLN-04 | Reminders by push notification at the user's chosen time. | P4 |

## ENG — Engagement

| ID | Requirement | Priority |
| --- | --- | --- |
| ENG-01 | Streaks, weekly goals and achievements. | P4 |
| ENG-02 | Daily challenges. | P4 |
| ENG-03 | Optional leaderboards (friends or global). | P4 |

## ACC — Accounts & payments

| ID | Requirement | Priority |
| --- | --- | --- |
| ACC-01 | Account deletion and data export, available from settings. | P1 |
| ACC-02 | Free and premium plans. | P4 |
| ACC-03 | AI usage limits per plan (for example, a number of AI corrections per day). | P4 |
| ACC-04 | Payments with Google Play Billing, App Store in-app purchase and card on the web. | P4 |
| ACC-05 | Premium content. | P4 |
| ACC-06 | A plan for schools and teachers: classes, assignments, student progress. | Later |
| ACC-07 | Plan limits per plan: tests per day, practice exercises per day, placement tests in total. Free: 1 test a day, unlimited practice exercises (changed 2026-12-15, was 30 a day), 1 placement test. Premium: no caps. The day resets at 00:00 UTC. | P4 |
| ACC-08 | The server enforces every limit and the app shows the usage and when it resets. A limit applies when something starts, never in the middle of a test or a recording. | P4 |
| ACC-09 | An administrator can give or remove premium by hand (support, gifts, testing), with an audit entry. The administrator finds the learner by e-mail. | P4 |
| ACC-10 | Restore purchases, and a subscription valid on every platform of the same account. | P4 |
| ACC-11 | Rewarded ads give a free learner extra practice attempts (mobile only). | P4+ |

## CMS — Content management (admin)

| ID | Requirement | Priority |
| --- | --- | --- |
| CMS-01 | Create and edit items (questions, prompts, tasks). | P1 |
| CMS-02 | Organize items by skill, task type, difficulty/CEFR level and exam tags. | P1 |
| CMS-03 | Upload audio, images and texts. Generate listening audio with text-to-speech in several accents, with human review. | P1 |
| CMS-04 | Define correct answers, partial-credit rules, scoring rubrics and explanations. | P1 |
| CMS-05 | Publish, unpublish and version items. | P1 |
| CMS-06 | Roles: admin, editor, reviewer. Nothing is published without review. | P1 |
| CMS-07 | Usage statistics per item (accuracy, average time, how well it separates strong and weak users), used to calibrate difficulty. | P2 |
| CMS-08 | AI-assisted item generation, always with human review before publishing. | P2 |
| CMS-09 | Configure exam profiles: sections, timing, rules and score-scale mapping. | P3 |
