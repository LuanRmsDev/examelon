-- An open mock test (docs/15-mock-tests-plan.md): which questions the server handed out for each section, when each section started
-- and ends, and how what was answered scored. It never holds an answer or a recording. Rows are deleted when they are two days old.
CREATE TABLE mock_sessions (
    id          VARCHAR(36)   PRIMARY KEY,
    user_id     VARCHAR(64)   NOT NULL,                   -- the Supabase user id
    exam        VARCHAR(40)   NOT NULL,                   -- the exam code, for example toefl_ibt
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at TIMESTAMP WITH TIME ZONE,                 -- NULL while the test is open
    state       TEXT          NOT NULL                    -- JSON: the sections, what each handed out and how it scored
);

CREATE INDEX mock_sessions_user_idx ON mock_sessions (user_id, created_at);
