-- The audio catalog. The files live in the R2 bucket; this table says what each one is.
-- Plain SQL types only, so the same script runs on PostgreSQL and on H2 in the tests.
CREATE TABLE clips (
    id          VARCHAR(64)  PRIMARY KEY,
    exercise    VARCHAR(32)  NOT NULL,            -- e.g. listen-repeat
    skill       VARCHAR(32)  NOT NULL,            -- e.g. speaking
    language    VARCHAR(8)   NOT NULL,
    text        TEXT         NOT NULL,            -- the transcript
    accent      VARCHAR(64)  NOT NULL,
    length      VARCHAR(8)   NOT NULL,            -- short, medium or long
    word_count  INTEGER      NOT NULL,
    duration_ms INTEGER      NOT NULL,
    audio_key   VARCHAR(255) NOT NULL,            -- object key in the bucket
    source      VARCHAR(64)  NOT NULL,
    source_clip VARCHAR(128) NOT NULL,
    license     VARCHAR(32)  NOT NULL,
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT clips_length_check CHECK (length IN ('short', 'medium', 'long'))
);

CREATE INDEX clips_exercise_idx ON clips (exercise, active);
