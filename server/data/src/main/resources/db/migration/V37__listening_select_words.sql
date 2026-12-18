-- A listening question can now ask the learner to tap the words of the transcript that differ from the recording (PTE Highlight
-- Incorrect Words), for mock tests only. Only the list of allowed engines changes.
ALTER TABLE listening_questions DROP CONSTRAINT listening_questions_engine_check;
ALTER TABLE listening_questions ADD CONSTRAINT listening_questions_engine_check
    CHECK (engine IN ('MULTIPLE_CHOICE', 'TRUE_FALSE_NG', 'FILL_BLANKS', 'DICTATION', 'MATCHING', 'WRITTEN_RESPONSE', 'SELECT_WORDS'));
