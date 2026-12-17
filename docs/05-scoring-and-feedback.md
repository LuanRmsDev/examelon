# 05 — Scoring and feedback

## Principle

**One unified evaluation engine, with criteria specific to each skill and, when relevant, to each exam.**

**Important:** never promise that an AI-generated score equals an official IELTS, TOEFL or other exam score. Examelon offers **estimates** aligned with each exam's public criteria and makes the uncertainty clear.

## Criteria per skill (internal scale)

| Skill | Criteria |
| --- | --- |
| Listening | Comprehension, identifying specific information, interpretation (inference, attitude, purpose) |
| Speaking | Fluency, pronunciation, vocabulary, grammar, coherence, task response |
| Reading | Comprehension, interpretation, vocabulary in context |
| Writing | Grammar, coherence and cohesion, vocabulary, structure, task achievement |
| Grammar | Grammatical accuracy |
| Vocabulary | Range, precision, use in context |

## What the system produces

For every scored activity and in aggregate:

- an overall score,
- a score per skill,
- an estimated CEFR level (A1–C2) for each skill and overall,
- an estimated score range on the target exam's scale (when one is set and the model is calibrated),
- detailed feedback,
- recommendations for improvement (these feed the "Recommended for you" block).

## Current level classification

The user always sees their current level **in each skill**, plus an overall level (PRG-12). Levels use CEFR (A1–C2). There are six skill levels: **Listening, Speaking, Reading, Writing, Grammar and Vocabulary.** Grammar and Vocabulary share one practice area in the app (GRV), but each has its own level.

### Level status

| Status | Meaning | Shown as |
| --- | --- | --- |
| Not assessed | No scored data for the skill yet | A "Take a quick check" call to action |
| Provisional | Based on the diagnostic, or on less evidence than the minimum below | Level + "Provisional" tag + "N more exercises to confirm" |
| Established | The minimum evidence has been reached | Level with a confidence indicator, no tag |
| Needs update | No scored activity in the skill for 90 days | Level greyed out + "Practice to update" |

### Minimum evidence per skill (based on market tests)

A skill level stops being "Provisional" when the user has, **within the last 90 days**, at least:

| Skill | Minimum to leave "Provisional" | Market reference |
| --- | --- | --- |
| Listening | 15 scored questions from at least 3 different recordings | The Oxford Placement Test uses about 15 listening questions. |
| Reading | 20 scored questions from at least 3 different texts | EF SET uses about 50 reading questions in one sitting, about 6 per text. The Oxford Placement Test covers reading inside its ~30 Use of English questions. |
| Grammar | 15 scored questions | The Oxford Placement Test uses about 30 Use of English questions covering grammar and vocabulary together (about 15 each). |
| Vocabulary | 15 scored questions | Same as Grammar. |
| Writing | 2 scored tasks: one short functional text (for example an email, ≥ 50 words) and one extended text (essay or report, ≥ 250 words) | Linguaskill Writing: an email (minimum 50 words, 25% of the score) and an essay or report (minimum 250 words, 75%). |
| Speaking | 5 scored responses across at least 3 task types, including at least one extended turn of about 1 minute | Linguaskill Speaking: five sections in 16 minutes (a 1-minute presentation, a summary, a discussion, a recommendation and an argument). |

Extra conditions:

- The questions must span at least two adjacent CEFR bands, so a level is never based only on items that were too easy or too hard.
- The 90-day window is an Examelon rule. It keeps the level current for a practice app.
- **Phase 2 precision rule.** Once items are calibrated with IRT, a level is established when the standard error of the ability estimate is ≤ 0.35 logits (stricter target: 0.30) **and** the minimums above are met. Operational adaptive tests combine a standard-error threshold with minimum item counts in the same way. Linguaskill, for example, stops when the candidate's level is identified accurately, not after a fixed number of questions.

### Overall level

- The overall level is the **average of the four core skills** (Listening, Reading, Speaking, Writing) on the internal scale, mapped to CEFR. This follows the market standard: TOEFL, IELTS and DET overall scores are averages of the four skills.
- Grammar and Vocabulary are shown separately and do not count in the overall level.
- The overall level is "Established" only when all four core skills are established. Otherwise it is "Provisional", and the app lists the skills still missing.
- Skills that have not been assessed do not count.

### Other rules

| Rule | Detail |
| --- | --- |
| Per-skill level | From the skill ability estimate (internal 0–100) mapped to CEFR bands. |
| Stability | The level of each skill is the average of its score in the newest placement test and the newest mock test of each exam (decided 2026-12-15, replacing a rule that moved a level one step per test). Only exams whose own result covers every level from A1 to C2 count (decided 2026-12-17, `ExamProfile.resultLevels`): Cambridge C1 Advanced (B2 to C2) and TOEIC Listening & Reading (A1 to C1) are saved and shown but leave the level alone. A new sitting replaces the older one of the same test, so one exercise never moves it and a retake shows at once. Practice does not change it. |
| Progress to next level | A bar from the lower edge of the current band to the next band. |
| Confidence | Low, medium or high, based on the amount, spread and recency of data. |
| History | Every level change is saved with its date (PRG-13). |
| Wording | Always "estimated level". It is never presented as a certificate or an official result. |

Sources for these rules: [Oxford Placement Test format (University of Bologna guide)](https://corsi.unibo.it/2cycle/SpecializedTranslation/entrance-test-samples-for-the-international-ma-in-specialized-translation/oopt-test-en.pdf/@@download/file/OOPT%20TEST%20EN.pdf), [EF SET Reading](https://www.ef.edu/english-tests/efset/reading/), [Linguaskill test format](https://cambridgeenglish.org/exams-and-tests/linguaskill/test-format), [CAT stopping rules study (Behavior Research Methods, 2018)](https://ifp.nyu.edu/2018/journal-article-abstracts/s13428-018-1068-x/), [CAT stopping rules overview](https://metricgate.com/docs/cat-stopping-rules/).

## Scoring layers

```mermaid
flowchart LR
  A[Item response] --> B[Item score<br/>0–1, partial credit]
  B --> C[Skill ability estimate<br/>internal 0–100]
  C --> D[CEFR level<br/>A1–C2]
  C --> E[Exam-scale estimate<br/>range, per exam mapping]
```

1. **Item score.** Objective items are scored automatically against the answer key, using each engine type's partial-credit rules (see 06). Open items (speaking, writing) are scored by the AI pipeline below.
2. **Skill ability estimate.** An internal 0–100 score per skill, updated after each attempt and weighted by item difficulty and recency. Phase 2 may move to item response theory (IRT) once there is enough response data.
3. **CEFR level.** Bands on the internal scale. Thresholds are calibrated with real data.
4. **Exam-scale estimate.** Converts the internal estimate to each exam's scale (for example, IELTS 0–9, TOEFL 1–6) as a **range**. Mappings MUST use official concordance tables where they exist and be calibrated with users' official results (opt-in). Never invent equivalences.

## Scoring open answers with AI (speaking and writing)

```mermaid
flowchart LR
  R[Recording or text] --> STT[Speech-to-text<br/>speaking only]
  STT --> F[Acoustic features<br/>pace, pauses, pronunciation]
  R --> L[LLM rubric scoring<br/>structured JSON]
  STT --> L
  F --> L
  L --> C[Calibration layer]
  C --> FB[Feedback generation]
  FB --> O[Result shown to the user]
```

Rules:

- Rubric scoring returns **structured JSON**, which is validated against a schema. Invalid output is retried, then fails gracefully.
- Store, for every scored response, the **rubric version, prompt version, model/provider and timestamp** so results can be audited and re-scored.
- Pronunciation and fluency metrics come from a speech/pronunciation-assessment service, not from the LLM guessing from text.
- A calibration layer adjusts raw AI scores using a "golden set" of answers scored by qualified human raters.
- Track agreement between AI and human raters per criterion. Exam-scale estimates are only shown when agreement reaches the target (to be defined).

## Exam-specific rubrics (Phase 3)

Each exam profile defines its own criteria and scale. Build them from **official public descriptors**. Known examples:

| Exam | Productive-skill criteria (public) |
| --- | --- |
| IELTS Writing | Task Achievement (Task 1) / Task Response (Task 2); Coherence and Cohesion; Lexical Resource; Grammatical Range and Accuracy |
| IELTS Speaking | Fluency and Coherence; Lexical Resource; Grammatical Range and Accuracy; Pronunciation |
| SVAR | Subscores: pronunciation, fluency, active listening, spoken English understanding, vocabulary, grammar |
| TOEFL, PTE, DET, Cambridge, TOEIC | Use each owner's published scoring guides (to be collected when implementing) |

## Feedback principles

1. **Explain what is wrong, why it is wrong, and how to improve.**
2. **Prioritize:** lead with the three issues that would raise the score most.
3. **Be specific:** quote the user's words and show the corrected version.
4. **Show a model:** an improved answer about one level above the user's.
5. **Stay encouraging and honest:** acknowledge strengths, never inflate scores.
6. **Use the user's native language as context** (ONB-02) to name likely interference patterns, but always explain in English.

## Example feedback payload

```json
{
  "attemptId": "att_123",
  "skill": "speaking",
  "taskType": "speak_free_topic",
  "scores": {
    "internal": 68,
    "cefr": "B2",
    "criteria": {
      "fluency": 70,
      "pronunciation": 64,
      "vocabulary": 72,
      "grammar": 66,
      "coherence": 69
    },
    "examEstimate": {
      "exam": "ielts_academic",
      "low": 6.0,
      "high": 6.5,
      "confidence": "medium"
    }
  },
  "topIssues": [
    {
      "criterion": "grammar",
      "quote": "If I would have more time",
      "suggestion": "If I had more time",
      "why": "Second conditional uses the past simple in the if-clause."
    }
  ],
  "strengths": ["Clear structure with an introduction and an example"],
  "modelAnswer": "…",
  "meta": {
    "rubricVersion": "spk-free-v3",
    "promptVersion": "p-2026-11-01",
    "provider": "llm:vendorX/model-y",
    "scoredAt": "2026-11-15T12:00:00Z"
  }
}
```

## Required disclaimers

Show near any exam-scale estimate, and in the app's terms:

> "Estimated score based on Examelon practice. It is not an official score. Official scores are only available from the official test. Examelon is not affiliated with or endorsed by ETS, the IELTS partners, Cambridge University Press & Assessment, Duolingo, Pearson or SHL."
