-- Supabase exposes every public table to the anon key. Row level security on with no policies: only the server
-- (the database owner, which bypasses RLS) can read or write listening data, answer keys included.
ALTER TABLE listening_passages ENABLE ROW LEVEL SECURITY;
ALTER TABLE listening_questions ENABLE ROW LEVEL SECURITY;
ALTER TABLE listening_tests ENABLE ROW LEVEL SECURITY;
ALTER TABLE listening_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE listening_answers ENABLE ROW LEVEL SECURITY;

-- Attempts belong to a learner, so deleting the account must delete them (their answers go with them, ON DELETE CASCADE).
-- Same function as V5 plus the attempts, in the same transaction.
CREATE OR REPLACE FUNCTION public.delete_own_account() RETURNS void
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = ''
AS $$
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'not signed in' USING ERRCODE = '28000';
    END IF;
    DELETE FROM public.listening_attempts WHERE user_id = auth.uid()::text;
    DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;
