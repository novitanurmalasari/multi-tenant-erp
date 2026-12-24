-- Platform administration and user access control.

-- A company can be suspended by the platform admin: nobody of it can sign in, and
-- tokens already handed out stop working at once.
ALTER TABLE tenants ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
    CHECK (status IN ('ACTIVE', 'SUSPENDED'));
ALTER TABLE tenants ADD COLUMN status_changed_at TIMESTAMPTZ;

-- SUPER_ADMIN runs the platform and belongs to no company; everyone else belongs to one.
ALTER TABLE users ALTER COLUMN tenant_id DROP NOT NULL;
ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('SUPER_ADMIN', 'ADMIN', 'STAFF'));
ALTER TABLE users ADD CONSTRAINT ck_users_tenant_by_role
    CHECK ((role = 'SUPER_ADMIN') = (tenant_id IS NULL));

ALTER TABLE users ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
-- Set for accounts created with a temporary password: the user must choose a new one first.
ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
-- Every token carries the session version it was issued with. Raising it (password change,
-- reset, role change, deactivation) makes all earlier tokens invalid at once.
ALTER TABLE users ADD COLUMN session_version INTEGER NOT NULL DEFAULT 0;
