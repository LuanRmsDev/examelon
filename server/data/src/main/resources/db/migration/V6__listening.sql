-- Listening practice: recordings, their questions, the tests that put them in an exam's order, and learners' attempts.
-- Plain SQL types only, so the same script runs on PostgreSQL and on H2 in the tests. JSON columns are TEXT.

-- One recording (a conversation, an announcement, a talk) with its transcript.
CREATE TABLE listening_passages (
    id          VARCHAR(64)  PRIMARY KEY,
    task_type   VARCHAR(32)  NOT NULL,            -- listen_comprehension, choose_response, dictation, ...
    title       VARCHAR(160) NOT NULL,
    accent      VARCHAR(64)  NOT NULL,
    cefr_level  VARCHAR(2)   NOT NULL,
    topics      TEXT         NOT NULL DEFAULT '[]', -- JSON array of strings
    transcript  TEXT         NOT NULL,            -- JSON array of {startMs, endMs, text, speaker}
    audio_key   VARCHAR(255) NOT NULL,            -- object key in the bucket
    duration_ms INTEGER      NOT NULL,
    source      VARCHAR(64)  NOT NULL DEFAULT 'original',
    status      VARCHAR(16)  NOT NULL DEFAULT 'draft',
    reviewed_by VARCHAR(254),
    reviewed_at TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT listening_passages_status_check CHECK (status IN ('draft', 'in_review', 'published', 'retired'))
);

CREATE TABLE listening_questions (
    id           VARCHAR(64) PRIMARY KEY,
    passage_id   VARCHAR(64) NOT NULL REFERENCES listening_passages (id),
    ord          INTEGER     NOT NULL,
    engine       VARCHAR(24) NOT NULL,
    prompt       TEXT        NOT NULL,
    options      TEXT        NOT NULL DEFAULT '[]', -- JSON array of {id, text}
    slot_labels  TEXT        NOT NULL DEFAULT '[]', -- JSON array of strings
    select_count INTEGER     NOT NULL DEFAULT 1,
    answer_key   TEXT        NOT NULL,              -- JSON AnswerKey. Never sent to an app before the learner answers.
    explanation  TEXT        NOT NULL DEFAULT '',
    evidence     TEXT,                              -- JSON {startMs, endMs}
    max_score    INTEGER     NOT NULL DEFAULT 1,
    CONSTRAINT listening_questions_engine_check CHECK (engine IN ('MULTIPLE_CHOICE', 'TRUE_FALSE_NG', 'FILL_BLANKS', 'DICTATION', 'MATCHING'))
);

CREATE INDEX listening_questions_passage_idx ON listening_questions (passage_id, ord);

-- A test is a blueprint: the parts of an exam's Listening section in order.
CREATE TABLE listening_tests (
    id             VARCHAR(64)  PRIMARY KEY,
    exam           VARCHAR(32)  NOT NULL,         -- exam code from docs/02
    title          VARCHAR(160) NOT NULL,
    kind           VARCHAR(8)   NOT NULL,         -- full or mini
    time_limit_sec INTEGER,
    format_version VARCHAR(32),                   -- which version of the exam's format this follows
    parts          TEXT         NOT NULL,         -- JSON array of {passageId, title, instructions, replayLimit}
    status         VARCHAR(16)  NOT NULL DEFAULT 'draft',
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT listening_tests_kind_check CHECK (kind IN ('full', 'mini')),
    CONSTRAINT listening_tests_status_check CHECK (status IN ('draft', 'in_review', 'published', 'retired'))
);

CREATE INDEX listening_tests_exam_idx ON listening_tests (exam, status);

CREATE TABLE listening_attempts (
    id           VARCHAR(36)  PRIMARY KEY,
    user_id      VARCHAR(64)  NOT NULL,           -- the Supabase user id
    test_id      VARCHAR(64)  NOT NULL REFERENCES listening_tests (id),
    mode         VARCHAR(8)   NOT NULL,
    earned       DOUBLE PRECISION NOT NULL,
    max_score    DOUBLE PRECISION NOT NULL,
    replays_used INTEGER      NOT NULL DEFAULT 0,
    duration_sec INTEGER      NOT NULL DEFAULT 0,
    finished_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT listening_attempts_mode_check CHECK (mode IN ('practice', 'exam'))
);

CREATE INDEX listening_attempts_user_idx ON listening_attempts (user_id, finished_at);

CREATE TABLE listening_answers (
    attempt_id  VARCHAR(36) NOT NULL REFERENCES listening_attempts (id) ON DELETE CASCADE,
    question_id VARCHAR(64) NOT NULL REFERENCES listening_questions (id),
    answer      TEXT        NOT NULL,             -- JSON array of strings
    earned      DOUBLE PRECISION NOT NULL,
    max_score   DOUBLE PRECISION NOT NULL,
    PRIMARY KEY (attempt_id, question_id)
);
