-- Same reasoning as V2: only the server may touch the audit log, never the Supabase anon key.
ALTER TABLE admin_audit_log ENABLE ROW LEVEL SECURITY;

-- The trail is append-only: not even the server's own role can rewrite or delete an entry.
CREATE FUNCTION admin_audit_log_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'admin_audit_log is append-only';
END;
$$;

CREATE TRIGGER admin_audit_log_no_change
    BEFORE UPDATE OR DELETE ON admin_audit_log
    FOR EACH ROW EXECUTE FUNCTION admin_audit_log_append_only();
