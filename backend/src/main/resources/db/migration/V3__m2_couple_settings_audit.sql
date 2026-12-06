-- My World — M2 Couple Settings Timestamp Support

ALTER TABLE couple_spaces
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();
