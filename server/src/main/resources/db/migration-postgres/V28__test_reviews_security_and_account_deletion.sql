-- Supabase exposes every public table to the anon key. Row level security on with no policies: only the server can touch these.
ALTER TABLE test_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE placement_speaking ENABLE ROW LEVEL SECURITY;

-- Same function as V26 plus the test reviews and the open speaking questions.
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
    DELETE FROM public.test_reviews WHERE user_id = auth.uid()::text;
    DELETE FROM public.level_snapshots WHERE user_id = auth.uid()::text;
    DELETE FROM public.placement_speaking WHERE user_id = auth.uid()::text;
    DELETE FROM public.placement_sessions WHERE user_id = auth.uid()::text;
    DELETE FROM public.learner_profiles WHERE user_id = auth.uid()::text;
    DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;
