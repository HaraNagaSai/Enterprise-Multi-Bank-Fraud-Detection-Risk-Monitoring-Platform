-- V4: Password reset tokens table + phone number column + superadmin contact update

-- Add phone number to app_users
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS phone VARCHAR(30);

-- Update superadmin contact details
UPDATE app_users
SET email = 'haranagasai4747@gmail.com',
    phone = '+919346251951'
WHERE username = 'superadmin';

-- Password reset OTP tokens
CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT       NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    token_hash        VARCHAR(128) NOT NULL UNIQUE,
    channel           VARCHAR(10)  NOT NULL,
    expires_at        TIMESTAMPTZ  NOT NULL,
    used              BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_prt_user_id ON password_reset_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_prt_token   ON password_reset_tokens(token_hash);
CREATE INDEX IF NOT EXISTS idx_prt_expires ON password_reset_tokens(expires_at);

-- Purge ALL previous password history for superadmin
DELETE FROM user_password_history
WHERE user_id = (SELECT id FROM app_users WHERE username = 'superadmin');
