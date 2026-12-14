-- Daily usage counters (docs/14-plans-limits-and-progress-plan.md): how many practice exercises and tests a free learner
-- started on a day (UTC), so the free plan's limits can be enforced on the server. Counts only: nothing about what was practiced.
-- Premium learners are not counted. Rows older than a week are deleted by the server.
CREATE TABLE usage_counters (
    user_id  VARCHAR(64) NOT NULL,                 -- the Supabase user id
    metric   VARCHAR(32) NOT NULL,                 -- practice_started or test_started
    used_on  DATE        NOT NULL,                 -- the UTC day
    used     INTEGER     NOT NULL,
    PRIMARY KEY (user_id, metric, used_on),
    CONSTRAINT usage_counters_used_check CHECK (used >= 0),
    CONSTRAINT usage_counters_metric_check CHECK (metric IN ('practice_started', 'test_started'))
);
