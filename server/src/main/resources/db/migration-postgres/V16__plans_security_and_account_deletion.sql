-- Supabase exposes every public table to the anon key. Row level security on with no policies: only the server
-- (the database owner, which bypasses RLS) can read or write subscriptions. A learner must never be able to give themselves premium.
ALTER TABLE subscriptions ENABLE ROW LEVEL SECURITY;

-- The plan record belongs to the account, so deleting the account deletes it in the same transaction.
-- Same function as V12 plus the subscription. (A paid store subscription is cancelled in the store, not here.)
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
    DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;
