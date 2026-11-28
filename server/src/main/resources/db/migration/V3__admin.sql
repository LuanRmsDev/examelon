-- Admin dashboard: who changed a clip and when, a content hash to spot duplicate uploads, and an audit trail.
ALTER TABLE clips ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;
ALTER TABLE clips ADD COLUMN checksum_sha256 VARCHAR(64);
ALTER TABLE clips ADD COLUMN updated_by VARCHAR(254);

CREATE TABLE admin_audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actor       VARCHAR(254) NOT NULL,
    action      VARCHAR(64)  NOT NULL,
    target      VARCHAR(255),
    detail      TEXT,
    ip          VARCHAR(64)
);

CREATE INDEX admin_audit_log_time_idx ON admin_audit_log (occurred_at);
