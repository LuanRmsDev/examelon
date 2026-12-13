-- Supabase exposes every public table to the anon key. Row level security on with no policies: only the server can touch it.
-- The table holds event ids only, no learner id, so delete_own_account has nothing to remove from it.
ALTER TABLE billing_events ENABLE ROW LEVEL SECURITY;
