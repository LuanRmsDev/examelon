-- Supabase exposes every public table to the anon key through its REST API. Turn row level security on with no
-- policies, so only the server (which connects as the database owner and bypasses RLS) can read or write clips.
ALTER TABLE clips ENABLE ROW LEVEL SECURITY;
