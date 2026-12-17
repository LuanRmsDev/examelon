-- A listening question can now ask for a short written text (a summary of a conversation, a description of a picture),
-- assessed like a written answer. Only the list of allowed engines changes.
ALTER TABLE listening_questions DROP CONSTRAINT listening_questions_engine_check;
ALTER TABLE listening_questions ADD CONSTRAINT listening_questions_engine_check
    CHECK (engine IN ('MULTIPLE_CHOICE', 'TRUE_FALSE_NG', 'FILL_BLANKS', 'DICTATION', 'MATCHING', 'WRITTEN_RESPONSE'));
