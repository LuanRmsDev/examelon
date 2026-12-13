-- The review of a finished test: every question as it was asked, what the learner answered, the right answer and the explanation;
-- for speaking, the sentence, what the recognizer heard and the word results. Owner decision 2026-12-13: kept so that the learner
-- can look at a test again (docs/14-plans-limits-and-progress-plan.md). Never a recording. Deleted with the account.
CREATE TABLE test_reviews (
    result_id  VARCHAR(36) PRIMARY KEY,                 -- the test_results row this belongs to
    user_id    VARCHAR(64) NOT NULL,                    -- the Supabase user id
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    questions  TEXT        NOT NULL                     -- JSON: [ReviewQuestion]
);

CREATE INDEX test_reviews_user_idx ON test_reviews (user_id, created_at);

-- The speaking questions of an open placement test: which clip was handed out for each, and (once the learner recorded it) how it
-- was scored. Only until the test is sent or two days pass; the review keeps what matters.
CREATE TABLE placement_speaking (
    session_id VARCHAR(36)  NOT NULL,
    idx        INTEGER      NOT NULL,
    user_id    VARCHAR(64)  NOT NULL,
    clip_id    VARCHAR(64)  NOT NULL,
    level      VARCHAR(2)   NOT NULL,
    result     TEXT,                                    -- JSON of the scored attempt; NULL until recorded
    PRIMARY KEY (session_id, idx)
);

CREATE INDEX placement_speaking_user_idx ON placement_speaking (user_id);
