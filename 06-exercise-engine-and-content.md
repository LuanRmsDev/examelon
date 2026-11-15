# 06 — Exercise engine and content

## The exercise engine

**A generic exercise engine supports every question type, so the app never needs separate logic for each exercise.** Every item has two independent classifications:

- **`engineType`** tells the app how to render and score the item.
- **`taskType`** is the pedagogical and exam classification that drives tagging and recommendations.

Many task types reuse the same engine type. Adding a new task type usually means only new content and configuration.

### Engine types

| `engineType` | Renders | Scoring |
| --- | --- | --- |
| `multiple_choice` | Single or multiple answer options (text, audio or image) | Exact match; partial credit configurable for multiple answers |
| `true_false_ng` | True / False / Not Given | Exact match |
| `fill_blanks` | Gaps typed in, chosen from a dropdown, or dragged | Per gap; accepted variants list |
| `word_completion` | Missing letters inside words | Per word; partial credit per letter optional |
| `matching` | Match headings or information to paragraphs, or pairs | Per pair |
| `ordering` | Reorder words, sentences or paragraphs | Exact order or adjacent-pair credit |
| `highlight` | Select a span in a text or transcript | Overlap with the target span |
| `dictation` | Type what you hear | Word-level accuracy |
| `free_text` | Short typed answer | AI or keyword rubric |
| `essay` | Long typed answer with word limits | AI rubric pipeline |
| `audio_recording` | Record a spoken answer (with prep and response timers) | STT + pronunciation + AI rubric |
| `image_description` | Prompt image + spoken or written answer | Same as `audio_recording` or `essay` |
| `conversation` | Multi-turn spoken or text exchange with AI | AI rubric per turn and overall |

### Task type taxonomy (initial)

| `taskType` | Skill | `engineType` | Appears in |
| --- | --- | --- | --- |
| `listen_comprehension` | Listening | `multiple_choice`, `fill_blanks`, `true_false_ng` | All exams |
| `choose_response` | Listening | `multiple_choice` | TOEFL, TOEIC |
| `photo_statement` | Listening | `multiple_choice` | TOEIC (Photographs) |
| `dictation` | Listening | `dictation` | PTE, DET |
| `highlight_incorrect_words` | Listening | `highlight` | PTE |
| `read_comprehension` | Reading | `multiple_choice`, `true_false_ng`, `matching` | IELTS, TOEFL, TOEIC, PTE, Cambridge, DET |
| `matching_headings` | Reading | `matching` | IELTS |
| `complete_words` | Reading/Vocab | `word_completion` | TOEFL, DET |
| `reorder_paragraphs` | Reading | `ordering` | PTE |
| `read_and_select` | Vocabulary | `multiple_choice` | DET |
| `grammar_choose_correct` | Grammar | `multiple_choice` | TOEIC, SVAR, Cambridge |
| `grammar_gap` | Grammar | `fill_blanks` | TOEIC, Cambridge |
| `build_sentence` | Grammar/Writing | `ordering` | TOEFL |
| `word_formation` | Grammar/Vocab | `fill_blanks` | Cambridge |
| `key_word_transformation` | Grammar | `free_text` | Cambridge |
| `spoken_error_identification` | Grammar | `multiple_choice` (audio) | SVAR |
| `read_aloud` | Speaking | `audio_recording` | PTE, SVAR |
| `listen_repeat` | Speaking | `audio_recording` | TOEFL, PTE, SVAR |
| `answer_short_question` | Speaking | `audio_recording` | PTE |
| `describe_image` | Speaking/Writing | `image_description` | PTE, DET, Cambridge |
| `speak_free_topic` | Speaking | `audio_recording` | IELTS, DET, SVAR |
| `speak_interview` | Speaking | `conversation` | IELTS, TOEFL, Cambridge, DET |
| `retell_lecture` | Speaking | `audio_recording` | PTE |
| `respond_to_situation` | Speaking | `audio_recording` | PTE |
| `write_essay` | Writing | `essay` | IELTS, Cambridge, PTE |
| `write_discussion` | Writing | `essay` | TOEFL |
| `write_email_letter` | Writing | `essay` | TOEFL, IELTS General Training |
| `describe_visual_data` | Writing | `essay` | IELTS Academic |
| `summarize` | Writing | `free_text` / `essay` | PTE, DET |

Extend this table as new exam task types are added. Keep the IDs stable once content exists.

### Item schema (example)

```json
{
  "id": "itm_0001",
  "version": 3,
  "status": "published",
  "skill": "listening",
  "taskType": "choose_response",
  "engineType": "multiple_choice",
  "cefrLevel": "B2",
  "difficulty": 0.62,
  "examTags": ["toefl_ibt", "toeic_lr"],
  "topics": ["workplace", "scheduling"],
  "accent": "en-GB",
  "estimatedDurationSec": 45,
  "modes": ["practice", "exam"],
  "assets": {
    "audio": "s3://content/itm_0001/prompt.mp3",
    "transcript": "Could you move the meeting to Thursday?"
  },
  "prompt": "Choose the best response.",
  "options": [
    {"id": "a", "text": "Sure, what time works for you?"},
    {"id": "b", "text": "It was on Tuesday."},
    {"id": "c", "text": "The room is on the third floor."}
  ],
  "answerKey": {"correct": ["a"]},
  "scoring": {"type": "exact", "maxScore": 1},
  "explanation": "Option A accepts the request and asks a natural follow-up. B answers a different question; C is unrelated.",
  "rules": {"maxReplaysExamMode": 1},
  "authoring": {"source": "original", "reviewedBy": "usr_rev_12", "reviewedAt": "2026-11-10"}
}
```

### Exam profile (example, Phase 3)

Exam profiles configure mock tests. They hold no content; they reference task types.

```json
{
  "exam": "toefl_ibt",
  "formatVersion": "2026-01-21",
  "sections": [
    {
      "id": "reading",
      "order": 1,
      "timeLimitMin": 30,
      "adaptive": "multistage_2",
      "taskTypes": ["complete_words", "read_comprehension"]
    },
    {
      "id": "listening",
      "order": 2,
      "timeLimitMin": 29,
      "adaptive": "multistage_2",
      "taskTypes": ["choose_response", "listen_comprehension"]
    },
    {
      "id": "writing",
      "order": 3,
      "timeLimitMin": 23,
      "adaptive": "none",
      "taskTypes": ["build_sentence", "write_email_letter", "write_discussion"]
    },
    {
      "id": "speaking",
      "order": 4,
      "timeLimitMin": 8,
      "adaptive": "none",
      "taskTypes": ["listen_repeat", "speak_interview"]
    }
  ],
  "scale": {"type": "band", "min": 1, "max": 6, "step": 0.5},
  "rules": {"pauseAllowed": false}
}
```

## Content management system (CMS)

An admin area to:

- create and edit questions,
- organize exercises by skill and task type,
- set difficulty and CEFR level,
- link questions to specific exams (exam tags),
- upload audio and texts, and generate audio with text-to-speech,
- define correct answers, partial-credit rules and scoring criteria,
- publish and unpublish content, with versioning,
- follow usage statistics (accuracy, time, discrimination) to calibrate difficulty.

### Item lifecycle

`draft → in_review → published → retired`

- Any edit to a published item creates a new version. Past attempts keep a reference to the version they used.
- Only reviewers can publish. AI-generated items always need human review.

## Content quality and licensing

- All content is original or properly licensed.
- Questions are **inspired by** exam formats. They never reproduce official or copyrighted test material.
- Answers and scoring criteria are validated before publishing.
- Content is reviewed by people with English-teaching expertise (for example, CELTA/DELTA-level teachers or experienced exam preparers).
- Audio: several accents and natural speed. Text-to-speech output is checked by a human. Recorded voice actors may be used for premium content.
- Trademarks: exam names are used only to describe what the app prepares for, never in the app name, logo or icon. Show a non-affiliation notice (see 05).
- Content should cover diverse contexts and names, avoid cultural bias, and avoid sensitive or offensive topics.

## Content production workflow

1. Define the target: task type, CEFR level, topic, exam tags.
2. Draft: a human writer, or AI-assisted generation from a template.
3. Generate assets: text-to-speech audio in the target accent, or images.
4. Review: language accuracy, answer key, difficulty, explanation quality.
5. Publish.
6. Calibrate: after real attempts, adjust difficulty and retire weak items.
