# 02 — Exams reference

Examelon does **not** split the app by exam. This file describes each exam so the product can:

- tag exercises with the exams where their task type appears,
- recommend practice for a target exam,
- build faithful mock tests (Phase 3),
- convert ability estimates into each exam's score scale.

> Facts were checked in November 2026. Sources are listed at the end. Formats change, so check again before building exam-specific content. Items marked **(verify)** were not confirmed.

## Exam codes

Use these identifiers in code, data and content tags.

| Code | Exam | Owner |
| --- | --- | --- |
| `toefl_ibt` | TOEFL iBT | ETS |
| `ielts_academic` | IELTS Academic | IELTS partners (British Council, IDP, Cambridge) |
| `ielts_general` | IELTS General Training | IELTS partners |
| `cambridge_b2_first` | Cambridge B2 First **(verify)** | Cambridge University Press & Assessment |
| `cambridge_c1_advanced` | Cambridge C1 Advanced | Cambridge University Press & Assessment |
| `cambridge_c2_proficiency` | Cambridge C2 Proficiency **(verify)** | Cambridge University Press & Assessment |
| `toeic_lr` | TOEIC Listening & Reading | ETS |
| `det` | Duolingo English Test | Duolingo |
| `pte_academic` | PTE Academic | Pearson |
| `svar` | SVAR Spoken English | SHL (formerly Aspiring Minds) |

CEFR (A1–C2) is **not** an exam. Examelon uses it as its internal common scale.

---

## TOEFL iBT (format since 21 January 2026)

- **Length:** about 2 hours in total, with roughly 1 h 23 min to 1 h 29 min of working time.
- **Section order:** Reading, Listening, Writing, Speaking.

| Section | Time | Items | Task types | Adaptive? |
| --- | --- | --- | --- | --- |
| Reading | 27–30 min | ~50 | Complete the Words; Read in Daily Life; Read an Academic Passage | Yes, two-stage |
| Listening | 25–29 min | ~47 | Listen and Choose a Response; Listen to a Conversation; Listen to an Announcement; Listen to an Academic Talk | Yes, two-stage |
| Writing | ~23 min | 12 | Build a Sentence; Write an Email; Write for an Academic Discussion | No |
| Speaking | ~8 min | 11 | Listen and Repeat; Take an Interview | No |

- **Scale:** 1–6 in half-band steps for each section and overall, aligned to CEFR. The overall score is the average of the four sections. During a two-year transition, score reports also show a comparable overall score on the old 0–120 scale.
- **To simulate:** the two-stage adaptive Reading and Listening; Build a Sentence (word ordering); the recorded interview.

## IELTS (Academic and General Training)

| Section | Time | Structure |
| --- | --- | --- |
| Listening | 30 min | 4 parts (two monologues, two conversations), 40 questions. Same for Academic and General. |
| Reading | 60 min | 40 questions. Academic: 3 long passages. General Training: 5–6 shorter texts. |
| Writing | 60 min | 2 tasks. Academic: a report on a graph, table, chart or process, plus an essay. General Training: a letter plus an essay. |
| Speaking | 11–14 min | 3 parts: introduction and interview, a solo talk on a topic, a discussion. Live with an examiner, and may be on a different day. |

- **Scale:** bands 0–9, including half bands.
- **To simulate:** Writing Task 1 with visual data; an AI examiner for the three Speaking parts; separate Academic and General Training modules.

## Cambridge C1 Advanced

Paper-based and digital versions have the same format.

| Paper | Time | Structure |
| --- | --- | --- |
| Reading and Use of English | 1 h 30 min | 8 parts, 56 questions |
| Writing | 1 h 30 min | 2 parts: a compulsory essay plus one task chosen from three; 220–260 words each |
| Listening | ~40 min | 4 parts, 30 questions; each recording is played twice |
| Speaking | 15 min per pair (23 min for three) | 4 parts, taken with another candidate and two examiners: interview (~2 min); long turn (1 min on two of three pictures, then ~30 s response from the partner); collaborative task (~3 min); discussion (~5 min) |

- **Scale:** Cambridge English Scale. C1 Advanced targets 180–199.
- **To simulate:** Use of English items (word formation, key word transformation, gap fill); paired speaking with an AI partner candidate.
- **B2 First and C2 Proficiency** belong to the same family. Their formats were not confirmed in this research. **(verify)**

## TOEIC Listening & Reading

About 2 hours and 200 multiple-choice questions.

| Section | Parts |
| --- | --- |
| Listening (~45 min, 100 q) | Part 1 Photographs (6), Part 2 Question-Response (25), Part 3 Conversations (39), Part 4 Talks (30) |
| Reading (75 min, 100 q) | Part 5 Incomplete Sentences (30), Part 6 Text Completion (16), Part 7 Reading Comprehension (54: 29 single passages, 25 multiple passages) |

- **Rules:** each recording plays once, and note-taking is not allowed (per EF's test guide).
- **Scale:** 10–990 overall (5–495 per section).
- **To simulate:** the pace of 200 questions, single-play audio, workplace contexts.
- TOEIC Speaking & Writing is a separate test and is not covered yet.

## Duolingo English Test (DET)

- **Length:** about 1 hour, taken at home: about 5 min of setup, about 45 min of adaptive graded questions, and about 10 min of ungraded Writing and Speaking samples that are sent to institutions.
- **13 question types, in test order:**
  1. Read and Select: decide whether each word is a real English word.
  2. Fill in the Blanks: complete a word when only its first half is shown.
  3. Read and Complete: type the missing endings of words in a paragraph.
  4. Listen and Type: type the sentence you hear (up to 3 plays).
  5. Interactive Reading: six questions on one passage.
  6. Interactive Listening: a campus situation; fill in words, choose replies, write a summary.
  7. Write About the Photo
  8. Interactive Writing: answer a question, then a follow-up on a new angle.
  9. Speak About the Photo
  10. Read, Then Speak: answer a written question aloud.
  11. Interactive Speaking: a short spoken conversation with a character; questions adapt to the answers.
  12. Writing Sample (ungraded, sent to schools)
  13. Speaking Sample (ungraded, video sent to schools)
- **Scale:** 10–160 overall and for each subscore, in steps of 5.
- **To simulate:** very short timed items; continuous adaptivity; a conversation with a character.

## PTE Academic

About 2 hours in three parts. Sources disagree on the length of each part.

| Part | Scored question types |
| --- | --- |
| 1. Speaking & Writing | Personal Introduction (unscored); Read Aloud; Repeat Sentence; Describe Image; Retell Lecture; Answer Short Question; Summarize Group Discussion (new in 2025); Respond to a Situation (new in 2025); Summarize Written Text; Write Essay |
| 2. Reading | Reading & Writing Fill in the Blanks (dropdown); Multiple Choice, Multiple Answers; Reorder Paragraphs; Fill in the Blanks (drag and drop); Multiple Choice, Single Answer |
| 3. Listening | Summarize Spoken Text; Multiple Choice, Multiple Answers; Fill in the Blanks (type in); Highlight Correct Summary; Multiple Choice, Single Answer; Select Missing Word; Highlight Incorrect Words; Write from Dictation |

- **Scale:** 10–90.
- **To simulate:** immediate spoken responses into the microphone; dictation; scoring in the style of an automated grader.

## SVAR (Spoken English Voice and Accent Recognition)

- **Context:** an automated spoken English test that employers use in hiring, especially for customer service, sales and call-center roles.
- **Delivery:** 15–20 minutes in a browser, with webcam and microphone, and no pause once started. The SHL fact sheet lists up to 38 items; prep guides describe about 45 questions in six sections. Some employers use their own variants.
- **Typical sections:**
  1. Reading: read sentences aloud.
  2. Listening (repeat): hear a sentence and repeat it exactly.
  3. Listening comprehension: a short workplace conversation, then multiple-choice questions.
  4. Grammar: hear three spoken versions of a sentence and pick the correct one.
  5. Error identification: hear a sentence with an error and name the error type.
  6. Free speech: 30–45 s to prepare, then up to 45 s of speaking.
- **Scores:** an overall score plus subscores for pronunciation, fluency, active listening, spoken English understanding, vocabulary and grammar (SHL). Prep guides say employers see results as percentiles.
- **Accent versions:** US, UK, Australian and Indian English, among others.
- **To simulate:** a fast speaking-only sequence with no pause; choice of accent version; a report by subscore.

---

## Shared task map

Many task types repeat across exams. These shared types are the core of the exercise bank and the best candidates for the MVP, because one piece of content serves several exams. `task_type` IDs and engine types are defined in [06-exercise-engine-and-content.md](06-exercise-engine-and-content.md).

| `task_type` | Skill | Appears in |
| --- | --- | --- |
| `listen_comprehension` (dialogue, announcement, talk) | Listening | All seven exams |
| `speak_interview` | Speaking | IELTS, TOEFL (Take an Interview), Cambridge, DET (Interactive Speaking) |
| `grammar_choose_correct` / `grammar_gap` / `build_sentence` | Grammar | TOEIC (Incomplete Sentences), Cambridge (Use of English), TOEFL (Build a Sentence), SVAR |
| `write_essay` / `write_discussion` | Writing | IELTS, Cambridge, PTE (Write Essay), TOEFL (Academic Discussion) |
| `listen_repeat` | Speaking | TOEFL (Listen and Repeat), PTE (Repeat Sentence), SVAR |
| `describe_image` (spoken or written) | Speaking, Writing | PTE (Describe Image), DET (Speak/Write About the Photo), Cambridge (Speaking long turn) |
| `speak_free_topic` | Speaking | IELTS (Part 2), DET (Read, Then Speak), SVAR (free speech) |
| `read_aloud` | Speaking | PTE (Read Aloud), SVAR (Reading) |
| `dictation` | Listening | PTE (Write from Dictation), DET (Listen and Type) |
| `choose_response` | Listening | TOEFL (Listen and Choose a Response), TOEIC (Question-Response) |
| `complete_words` | Reading, Vocabulary | TOEFL (Complete the Words), DET (Fill in the Blanks, Read and Complete) |
| `summarize` (text or audio) | Writing | PTE (Summarize Written/Spoken Text), DET (Interactive Listening) |
| `write_email_letter` | Writing | TOEFL (Write an Email), IELTS General Training (letter) |
| `describe_visual_data` | Writing | IELTS Academic (Task 1) |
| `spoken_error_identification` | Grammar | SVAR |
| `respond_to_situation` | Speaking | PTE (Respond to a Situation) |

## Score scales at a glance

| Exam | Scale | Notes |
| --- | --- | --- |
| TOEFL iBT | 1–6 (0.5 steps) | Comparable 0–120 reported until about 2028 |
| IELTS | 0–9 bands (0.5 steps) | Same scale for Academic and General Training |
| Cambridge | Cambridge English Scale | C1 Advanced: 180–199 |
| TOEIC L&R | 10–990 | 5–495 per section |
| DET | 10–160 (steps of 5) | Overall and subscores |
| PTE Academic | 10–90 | |
| SVAR | Overall + 6 subscores | Shown to employers as percentiles |

Mappings between these scales and CEFR MUST come from each owner's official concordance tables, which must be sourced when implementing. Do not invent equivalences.

## Sources

- [TOEFL 2026: format and task types — LingoLeap](https://lingoleap.ai/toefl/2026)
- [TOEFL iBT content and structure, 1–6 scale — ETS](https://www.ets.org/toefl/china/toefl/content-structure.html)
- [IELTS test format — British Council](https://takeielts.britishcouncil.org/take-ielts/ielts-test-format)
- [C1 Advanced exam format — Cambridge English](https://cambridgeenglish.org/exams-and-tests/advanced/exam-format/)
- [TOEIC L&R test format — IIBC](https://www.iibc-global.org/english/toeic/test/lr/about/format.html)
- [TOEIC listening — EF](https://www.ef.com/ca/english-tests/toeic/listening/)
- [Duolingo English Test question types — LingoLeap](https://lingoleap.ai/duolingo-english-test)
- [PTE Academic format — PrepEx](https://prepex.ai/pte/format)
- [SVAR Test 2026 guide — FACE Prep](https://faceprep.in/article/svar-test-complete-guide-2026/)
- [SVAR Spoken English (U.S.) fact sheet — SHL](https://service.shl.com/docs/SVAR%20-%20Spoken%20English%20%28U.S.%29.pdf)
