-- Invitations by e-mail instead of temporary passwords, and refresh tokens for the
-- cookie-based browser session.

-- An invited user has no password until they open the link in their invitation.
ALTER TABLE users ALTER COLUMN password_hash DROP NOT NULL;
-- Replaced by invitations: nobody receives a password chosen by someone else any more.
ALTER TABLE users DROP COLUMN must_change_password;

-- One-time links sent by e-mail: an invitation (set the first password) or a password
-- reset. Only a SHA-256 hash is stored, so a copy of the database holds no usable link.
CREATE TABLE account_tokens (
    id          UUID        PRIMARY KEY,
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose     VARCHAR(20) NOT NULL CHECK (purpose IN ('INVITATION', 'PASSWORD_RESET')),
    token_hash  CHAR(64)    NOT NULL UNIQUE,
    created_at  TIMESTAMPTZ NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ
);
CREATE INDEX idx_account_tokens_user ON account_tokens (user_id);

-- Refresh tokens, rotated at every use. All tokens descending from one sign-in share a
-- family; a token used twice means it was copied, and the whole family is revoked.
CREATE TABLE refresh_tokens (
    id               UUID        PRIMARY KEY,
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id        UUID        NOT NULL,
    token_hash       CHAR(64)    NOT NULL UNIQUE,
    -- The user's session version at issue: a password change or deactivation ends it.
    session_version  INTEGER     NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL,
    expires_at       TIMESTAMPTZ NOT NULL,
    used_at          TIMESTAMPTZ,
    revoked_at       TIMESTAMPTZ
);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
