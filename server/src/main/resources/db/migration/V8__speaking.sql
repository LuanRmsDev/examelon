-- Speaking practice (docs/12-speaking-plan.md). Prompts are content managed from the dashboard; attempts are what a
-- learner said (the transcript) and how it scored. The recording itself is never stored.
CREATE TABLE speaking_prompts (
    id               VARCHAR(64)  PRIMARY KEY,
    task             VARCHAR(16)  NOT NULL,           -- read_aloud or speak_topic
    title            VARCHAR(120) NOT NULL,
    text             TEXT         NOT NULL,           -- the passage to read, or the question to talk about
    level            VARCHAR(2)   NOT NULL,           -- CEFR, B1 to C1 for now
    exams            TEXT         NOT NULL DEFAULT '[]', -- JSON array of exam codes where the task type appears
    prep_seconds     INTEGER      NOT NULL DEFAULT 0,
    response_seconds INTEGER      NOT NULL,
    status           VARCHAR(16)  NOT NULL DEFAULT 'draft',
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT speaking_prompts_task_check CHECK (task IN ('read_aloud', 'speak_topic')),
    CONSTRAINT speaking_prompts_status_check CHECK (status IN ('draft', 'in_review', 'published', 'retired'))
);

CREATE INDEX speaking_prompts_status_idx ON speaking_prompts (status, task);

CREATE TABLE speaking_attempts (
    id          VARCHAR(36)  PRIMARY KEY,
    user_id     VARCHAR(64)  NOT NULL,                -- the Supabase user id
    prompt_id   VARCHAR(64)  NOT NULL REFERENCES speaking_prompts (id),
    task        VARCHAR(16)  NOT NULL,
    transcript  TEXT         NOT NULL,
    overall     INTEGER      NOT NULL,
    level       VARCHAR(2)   NOT NULL,
    duration_ms INTEGER      NOT NULL,
    feedback    TEXT         NOT NULL,                -- JSON SpeakingFeedback, so the history can show it again
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX speaking_attempts_user_idx ON speaking_attempts (user_id, created_at);
CREATE INDEX speaking_attempts_prompt_idx ON speaking_attempts (prompt_id);
