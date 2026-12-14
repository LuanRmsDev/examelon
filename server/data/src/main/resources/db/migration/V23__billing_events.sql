-- Payments (docs/14-plans-limits-and-progress-plan.md, step 7). The payment provider (RevenueCat) tells the server about every
-- purchase, renewal, cancellation and expiry by webhook; the server turns that into the learner's row in `subscriptions`.
-- Providers send an event more than once (retries), so each event id is kept to be applied once. No learner data in here.
CREATE TABLE billing_events (
    event_id    VARCHAR(100) PRIMARY KEY,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL
);

-- When the provider says the last change happened, so an old event that arrives late cannot undo a newer one.
ALTER TABLE subscriptions ADD COLUMN provider_event_at TIMESTAMP WITH TIME ZONE;
