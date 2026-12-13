-- Supabase exposes every public table to the anon key. Row level security on with no policies: only the server (the database
-- owner, which bypasses RLS) reads or writes results and levels. A learner must never be able to edit their own level.
ALTER TABLE test_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE level_snapshots ENABLE ROW LEVEL SECURITY;

-- Results and levels belong to the account: deleting the account deletes them in the same transaction.
-- Same function as V18 plus the two new tables.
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
    DELETE FROM public.speaking_attempts WHERE user_id = auth.uid()::text;
    DELETE FROM public.exercise_attempts WHERE user_id = auth.uid()::text;
    DELETE FROM public.subscriptions WHERE user_id = auth.uid()::text;
    DELETE FROM public.usage_counters WHERE user_id = auth.uid()::text;
    DELETE FROM public.test_results WHERE user_id = auth.uid()::text;
    DELETE FROM public.level_snapshots WHERE user_id = auth.uid()::text;
    DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;
