-- Lets a signed-in learner delete their own Supabase Auth user from the app (supabase.postgrest.rpc("delete_own_account")),
-- without the server or the app holding a service key. The function runs with its owner's rights and only ever
-- touches the row of the caller (auth.uid()); the learner's sessions and identities go with the user (ON DELETE CASCADE).
-- Examelon keeps no other per-learner rows today. When that changes, delete them here, in the same transaction.
CREATE FUNCTION public.delete_own_account() RETURNS void
    LANGUAGE plpgsql
    SECURITY DEFINER
    SET search_path = ''
AS $$
BEGIN
    IF auth.uid() IS NULL THEN
        RAISE EXCEPTION 'not signed in' USING ERRCODE = '28000';
    END IF;
    DELETE FROM auth.users WHERE id = auth.uid();
END;
$$;

REVOKE ALL ON FUNCTION public.delete_own_account() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.delete_own_account() TO authenticated;
