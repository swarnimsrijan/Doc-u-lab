CREATE TABLE users (
    user_id       UUID         PRIMARY KEY,
    email_id      VARCHAR(255) NOT NULL,
    username      VARCHAR(25)  NOT NULL,
    password      VARCHAR(100) NOT NULL,
    user_role     VARCHAR(20)  NOT NULL,
    blocked       BOOLEAN      NOT NULL DEFAULT FALSE,
    -- Bumped to revoke every outstanding refresh token (password change, block).
    token_version INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL
);

-- Emails are stored lower-cased; usernames keep their case but are unique ignoring it.
CREATE UNIQUE INDEX ux_users_email ON users (email_id);
CREATE UNIQUE INDEX ux_users_username_lower ON users (lower(username));
