-- An open placement test (docs/14-plans-limits-and-progress-plan.md): which questions the server handed out, so that the answers
-- can only be sent once, for the questions that were asked, by the learner who started it. It never holds an answer.
-- Rows are deleted when they are two days old.
CREATE TABLE placement_sessions (
    id           VARCHAR(36)   PRIMARY KEY,
    user_id      VARCHAR(64)   NOT NULL,                  -- the Supabase user id
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    submitted_at TIMESTAMP WITH TIME ZONE,                -- NULL while the test is open
    parts        VARCHAR(8000) NOT NULL                   -- JSON: [{"skill","level","setId","itemIds":[...]}]
);

CREATE INDEX placement_sessions_user_idx ON placement_sessions (user_id, created_at);
