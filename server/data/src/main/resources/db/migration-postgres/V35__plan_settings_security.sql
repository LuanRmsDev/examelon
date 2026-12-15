-- Supabase exposes every public table to the anon key. Row level security on with no policies: only the server can touch this.
-- It holds no learner data, so the account-deletion function does not change.
ALTER TABLE plan_settings ENABLE ROW LEVEL SECURITY;
