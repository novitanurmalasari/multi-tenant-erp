-- Control plane, in the "public" schema: which companies exist and who may sign in.
-- Each company's business data lives in its own schema (see db/tenant).

CREATE TABLE tenants (
    id           UUID         PRIMARY KEY,
    name         VARCHAR(150) NOT NULL,
    -- tenant_<id without dashes>; derived from the id, stored so operators can find it.
    schema_name  VARCHAR(63)  NOT NULL UNIQUE CHECK (schema_name ~ '^tenant_[0-9a-f]{32}$'),
    created_at   TIMESTAMPTZ  NOT NULL
);

-- Users are looked up by e-mail before the tenant is known (at login), so they live
-- here and the e-mail is unique across all tenants.
CREATE TABLE users (
    id             UUID         PRIMARY KEY,
    tenant_id      UUID         NOT NULL REFERENCES tenants (id),
    full_name      VARCHAR(150) NOT NULL,
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL
);
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));
CREATE INDEX idx_users_tenant ON users (tenant_id);
