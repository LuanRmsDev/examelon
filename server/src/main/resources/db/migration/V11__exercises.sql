-- Exercise sets (Grammar, Vocabulary, Reading, ...): a short set of questions on one topic or one text, and learners' attempts.
-- Plain SQL types only, so the same script runs on PostgreSQL and on H2 in the tests. JSON columns are TEXT.
CREATE TABLE exercise_sets (
    id             VARCHAR(64)  PRIMARY KEY,
    skill          VARCHAR(16)  NOT NULL,
    title          VARCHAR(160) NOT NULL,
    topic          VARCHAR(40)  NOT NULL,
    level          VARCHAR(2)   NOT NULL,
    exams          TEXT         NOT NULL DEFAULT '[]',   -- JSON array of exam codes
    instructions   TEXT         NOT NULL DEFAULT '',
    passage        TEXT,                                 -- the text to read (Reading)
    time_limit_sec INTEGER,
    items          TEXT         NOT NULL,                -- JSON array of items with their answer keys. Keys never leave the server before an answer.
    item_count     INTEGER      NOT NULL,
    status         VARCHAR(16)  NOT NULL DEFAULT 'draft',
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT exercise_sets_skill_check CHECK (skill IN ('grammar', 'vocabulary', 'reading')),
    CONSTRAINT exercise_sets_status_check CHECK (status IN ('draft', 'in_review', 'published', 'retired'))
);

CREATE INDEX exercise_sets_skill_idx ON exercise_sets (skill, status);

CREATE TABLE exercise_attempts (
    id           VARCHAR(36)  PRIMARY KEY,
    user_id      VARCHAR(64)  NOT NULL,           -- the Supabase user id
    set_id       VARCHAR(64)  NOT NULL REFERENCES exercise_sets (id),
    mode         VARCHAR(8)   NOT NULL,
    earned       DOUBLE PRECISION NOT NULL,
    max_score    DOUBLE PRECISION NOT NULL,
    duration_sec INTEGER      NOT NULL DEFAULT 0,
    answers      TEXT         NOT NULL DEFAULT '[]', -- JSON array of {questionId, answer}
    finished_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT exercise_attempts_mode_check CHECK (mode IN ('practice', 'exam'))
);

CREATE INDEX exercise_attempts_user_idx ON exercise_attempts (user_id, finished_at);
