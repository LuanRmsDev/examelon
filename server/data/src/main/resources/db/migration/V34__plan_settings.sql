-- The limits of a plan, set from the admin dashboard. One row per plan; only `free` is used today (premium has no caps).
-- A NULL column means no limit. No row means the defaults in the code (`PlanRules.FREE`). Nothing here is about a learner.
CREATE TABLE plan_settings (
    plan             VARCHAR(16) PRIMARY KEY,
    tests_per_day    INTEGER CHECK (tests_per_day IS NULL OR tests_per_day BETWEEN 0 AND 10000),
    practice_per_day INTEGER CHECK (practice_per_day IS NULL OR practice_per_day BETWEEN 0 AND 10000),
    placement_tests  INTEGER CHECK (placement_tests IS NULL OR placement_tests BETWEEN 0 AND 10000),
    updated_by       VARCHAR(254) NOT NULL,
    updated_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
