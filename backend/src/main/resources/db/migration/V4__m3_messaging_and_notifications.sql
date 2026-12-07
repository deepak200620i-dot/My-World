-- My World — M3 Messaging, Privacy Controls & Notifications Hardening

ALTER TABLE users
    ADD COLUMN read_receipts_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN typing_indicators_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX idx_messages_couple_seq_asc
    ON conversation_messages (couple_id, server_sequence ASC);

CREATE INDEX idx_receipts_recipient_msg
    ON message_receipts (recipient_id, message_id);

CREATE INDEX idx_device_tokens_user_active
    ON device_tokens (user_id)
    WHERE revoked_at IS NULL;
