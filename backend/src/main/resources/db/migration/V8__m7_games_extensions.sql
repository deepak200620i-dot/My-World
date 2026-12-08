-- My World — M7 Multiplayer Games Schema Extensions

ALTER TABLE game_sessions
    ALTER COLUMN board_state_json TYPE TEXT USING board_state_json::text,
    ADD COLUMN player_one_id UUID REFERENCES users(id),
    ADD COLUMN player_two_id UUID REFERENCES users(id),
    ADD COLUMN move_count INT NOT NULL DEFAULT 0,
    ADD COLUMN ended_reason VARCHAR(48),
    ADD COLUMN finished_at TIMESTAMPTZ;

ALTER TABLE game_moves
    ALTER COLUMN move_payload_json TYPE TEXT USING move_payload_json::text;

CREATE INDEX idx_game_sessions_couple_updated
    ON game_sessions (couple_id, updated_at DESC);

CREATE INDEX idx_game_moves_session_seq
    ON game_moves (session_id, sequence ASC);
