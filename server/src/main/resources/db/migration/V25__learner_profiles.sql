-- What a learner says about themselves after signing up (native language, goals, target exam, daily time, and a name, year of birth and country). Their level is not asked: the placement test finds it.
-- One row per learner. It is a set of answers to fixed questions (codes, no free text), not a record of what they did in the app.
CREATE TABLE learner_profiles (
    user_id         VARCHAR(64)  PRIMARY KEY,            -- the Supabase user id
    native_language VARCHAR(8)   NOT NULL,
    goals           VARCHAR(64)  NOT NULL,               -- up to three goal codes, comma separated
    target_exam     VARCHAR(32)  NOT NULL,               -- an exam code, or 'none'
    daily_minutes   INTEGER      NOT NULL,
    display_name    VARCHAR(60),                         -- what to call the learner; optional
    birth_year      INTEGER      NOT NULL,               -- only the year: the app is for learners of 13 and over
    country         VARCHAR(8),                          -- where they live (an ISO code or 'other'); optional
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
