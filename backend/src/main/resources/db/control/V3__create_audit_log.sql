-- Who did what, when and from where: administrative changes, sensitive business actions
-- and sign-ins. Rows are only ever added. tenant_id has no foreign key on purpose: the
-- trail of a deleted company stays.
CREATE TABLE audit_events (
    id          UUID PRIMARY KEY,
    occurred_at TIMESTAMPTZ  NOT NULL,
    tenant_id   UUID,
    actor_id    UUID,
    actor_name  VARCHAR(254),
    action      VARCHAR(40)  NOT NULL,
    target      VARCHAR(300),
    ip          VARCHAR(45)
);

-- A company admin reads their company's newest events; the platform admin reads all.
CREATE INDEX idx_audit_tenant_time ON audit_events (tenant_id, occurred_at DESC);
CREATE INDEX idx_audit_time ON audit_events (occurred_at DESC);
