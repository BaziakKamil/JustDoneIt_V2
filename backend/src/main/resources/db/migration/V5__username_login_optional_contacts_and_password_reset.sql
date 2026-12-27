ALTER TABLE users
    ADD COLUMN username VARCHAR(64),
    ADD COLUMN email    VARCHAR(255);

UPDATE users
SET username = 'user_' || REPLACE(id::text, '-', '')
WHERE username IS NULL;

ALTER TABLE users
    ALTER COLUMN username SET NOT NULL,
    ALTER COLUMN phone DROP NOT NULL;

ALTER TABLE users
    DROP CONSTRAINT uq_users_phone;

ALTER TABLE users
    ADD CONSTRAINT uq_users_username UNIQUE (username),
    ADD CONSTRAINT chk_users_username_format CHECK (username ~ '^[a-z0-9][a-z0-9._-]{2,63}$');

CREATE UNIQUE INDEX uq_users_phone ON users (phone) WHERE phone IS NOT NULL;
CREATE UNIQUE INDEX uq_users_email ON users (email) WHERE email IS NOT NULL;

CREATE TABLE password_reset_tokens (
    id              UUID PRIMARY KEY,
    user_id         UUID         NOT NULL,
    code_hash       VARCHAR(128) NOT NULL,
    channel         VARCHAR(16)  NOT NULL,
    failed_attempts INTEGER      NOT NULL DEFAULT 0,
    expires_at      TIMESTAMPTZ  NOT NULL,
    used_at         TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL,

    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_password_reset_channel CHECK (channel IN ('EMAIL', 'PHONE')),
    CONSTRAINT chk_password_reset_attempts CHECK (failed_attempts >= 0)
);

CREATE UNIQUE INDEX uq_password_reset_tokens_user_active
    ON password_reset_tokens (user_id)
    WHERE used_at IS NULL;

CREATE INDEX idx_password_reset_tokens_expires_at
    ON password_reset_tokens (expires_at);
