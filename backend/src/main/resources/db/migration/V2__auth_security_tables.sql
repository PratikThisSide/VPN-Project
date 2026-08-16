-- OpenMesh VPN — auth security tables (email verification, password reset)

CREATE TABLE email_verification_tokens (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash varchar(64) NOT NULL,
  expires_at timestamptz NOT NULL,
  consumed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_email_verify_hash ON email_verification_tokens (token_hash);
CREATE INDEX idx_email_verify_user ON email_verification_tokens (user_id);

CREATE TABLE password_reset_tokens (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash varchar(64) NOT NULL,
  expires_at timestamptz NOT NULL,
  consumed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_password_reset_hash ON password_reset_tokens (token_hash);
CREATE INDEX idx_password_reset_user ON password_reset_tokens (user_id);

-- Align audit_logs.ip_address with the entity mapping (varchar stores client IP as text)
ALTER TABLE audit_logs ALTER COLUMN ip_address TYPE varchar(255) USING ip_address::text;
-- Align refresh_tokens.ip_address with the entity mapping
ALTER TABLE refresh_tokens ALTER COLUMN ip_address TYPE varchar(255) USING ip_address::text;