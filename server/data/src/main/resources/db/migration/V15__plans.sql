-- Premium plans (docs/14-plans-limits-and-progress-plan.md). A learner with no row is on the free plan. A row is written by an
-- administrator (source 'admin') now, and by the payment provider's webhook later (source 'store' or 'stripe').
-- It holds no payment details: the store or the card processor keeps those.
CREATE TABLE subscriptions (
    user_id            VARCHAR(64)  PRIMARY KEY,         -- the Supabase user id
    plan               VARCHAR(16)  NOT NULL,
    source             VARCHAR(16)  NOT NULL,
    status             VARCHAR(16)  NOT NULL,
    current_period_end TIMESTAMP WITH TIME ZONE,         -- NULL: no end (a lifetime grant)
    note               VARCHAR(200),                     -- why an administrator granted it; never personal data
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT subscriptions_plan_check CHECK (plan IN ('premium')),
    CONSTRAINT subscriptions_source_check CHECK (source IN ('admin', 'store', 'stripe')),
    CONSTRAINT subscriptions_status_check CHECK (status IN ('active', 'grace', 'canceled', 'expired'))
);

CREATE INDEX subscriptions_status_idx ON subscriptions (status, current_period_end);
