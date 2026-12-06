-- My World — M1 Auth & Invite Hardening

ALTER TABLE refresh_tokens
    ADD COLUMN token_family_id UUID NOT NULL DEFAULT gen_random_uuid(),
    ADD COLUMN replaced_by_token_id UUID REFERENCES refresh_tokens(id);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (token_family_id);
CREATE INDEX idx_refresh_tokens_user_active ON refresh_tokens (user_id) WHERE revoked_at IS NULL;

CREATE INDEX idx_couple_invites_active
    ON couple_invites (couple_id, expires_at)
    WHERE used_at IS NULL AND revoked_at IS NULL;
