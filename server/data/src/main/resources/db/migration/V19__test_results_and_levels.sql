-- Test results and level history (docs/14-plans-limits-and-progress-plan.md). Only the OUTCOME of a test is kept: when, which
-- kind, the level per skill. Never the answers, written texts, transcripts or recordings.
CREATE TABLE test_results (
    id            VARCHAR(36) PRIMARY KEY,
    user_id       VARCHAR(64) NOT NULL,                 -- the Supabase user id
    kind          VARCHAR(16) NOT NULL,                 -- placement or mock
    taken_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    overall_cefr  VARCHAR(2)  NOT NULL,
    overall_score INTEGER     NOT NULL,
    skills        VARCHAR(1000) NOT NULL,               -- JSON: [{"skill","cefr","score"}]
    duration_sec  INTEGER     NOT NULL DEFAULT 0,
    CONSTRAINT test_results_kind_check CHECK (kind IN ('placement', 'mock')),
    CONSTRAINT test_results_cefr_check CHECK (overall_cefr IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    CONSTRAINT test_results_score_check CHECK (overall_score BETWEEN 0 AND 100),
    CONSTRAINT test_results_duration_check CHECK (duration_sec >= 0)
);

CREATE INDEX test_results_user_idx ON test_results (user_id, taken_at);

-- A row each time a learner's level changes (docs/05, PRG-13): what the progress graph draws.
CREATE TABLE level_snapshots (
    id            VARCHAR(36) PRIMARY KEY,
    user_id       VARCHAR(64) NOT NULL,
    changed_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    overall_cefr  VARCHAR(2)  NOT NULL,
    overall_score INTEGER     NOT NULL,
    skills        VARCHAR(1000) NOT NULL,
    CONSTRAINT level_snapshots_cefr_check CHECK (overall_cefr IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
    CONSTRAINT level_snapshots_score_check CHECK (overall_score BETWEEN 0 AND 100)
);

CREATE INDEX level_snapshots_user_idx ON level_snapshots (user_id, changed_at);
