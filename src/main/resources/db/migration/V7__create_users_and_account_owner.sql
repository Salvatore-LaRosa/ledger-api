CREATE TABLE users (
                       id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
                       username      VARCHAR(50)  NOT NULL,
                       password_hash VARCHAR(100) NOT NULL,
                       role          VARCHAR(20)  NOT NULL,
                       created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
                       CONSTRAINT uq_users_username UNIQUE (username),
    -- Usernames are stored normalized (lower case), so uniqueness is case-insensitive.
                       CONSTRAINT ck_users_username_format CHECK (username ~ '^[a-z0-9._-]{3,50}$'),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'))
);

COMMENT ON COLUMN users.password_hash IS
    'Output of the delegating password encoder (e.g. {bcrypt}...). Never a plain password.';

-- Account ownership. NULL for system accounts (TRANSIT, EXTERNAL) and for rows created before this migration.
ALTER TABLE accounts ADD COLUMN owner_id UUID;
ALTER TABLE accounts
    ADD CONSTRAINT fk_accounts_owner FOREIGN KEY (owner_id) REFERENCES users (id);
ALTER TABLE accounts
    ADD CONSTRAINT ck_accounts_owner_type CHECK (owner_id IS NULL OR type IN ('CUSTOMER', 'MERCHANT'));
CREATE INDEX ix_accounts_owner_id ON accounts (owner_id);