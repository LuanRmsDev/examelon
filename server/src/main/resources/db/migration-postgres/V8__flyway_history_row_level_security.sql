-- Supabase exposes every public table to the publishable key that ships in the apps, and Flyway keeps its own history
-- table there. Close it like the others: row level security on, no policies. Flyway connects as the table owner,
-- which bypasses RLS, so migrations keep working.
ALTER TABLE IF EXISTS public.flyway_schema_history ENABLE ROW LEVEL SECURITY;
